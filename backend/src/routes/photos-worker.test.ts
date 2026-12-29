import { beforeEach, describe, expect, it } from "bun:test";
import { writeFileSync } from "node:fs";
import { join } from "node:path";
import { eq } from "drizzle-orm";
import { photos } from "../context";
import db from "../db/client";
import { photoAssets, photoJobs } from "../db/schema";
import { json, resetPhotos, send, uploadPhoto, worker } from "../modules/photos/photos-test-helpers";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { PhotoDeriveResult, PhotoPage, PhotoWorkerJob } from "../types/photos";

let admin: string;

const result = (values: Partial<PhotoDeriveResult> = {}): PhotoDeriveResult => ({
  width: 40,
  height: 30,
  durationMs: null,
  takenAt: "2022-02-02T02:02:02",
  lat: null,
  lon: null,
  camera: null,
  contentId: null,
  tint: "#000000",
  colors: ["rood"],
  hasLive: false,
  ...values,
});
const claim = async (types = ["derive", "faces", "embed"], limit = 10) =>
  (await json<{ jobs: PhotoWorkerJob[] }>(worker("/claim", { types, limit }))).jobs;
const assetRow = (id: string) => db.select().from(photoAssets).where(eq(photoAssets.id, id)).get();
const jobsOf = (assetId: string) => db.select().from(photoJobs).where(eq(photoJobs.assetId, assetId)).all();

beforeEach(async () => {
  await setupTestDb();
  resetPhotos();
  admin = await login("admin");
});

describe("photo worker", () => {
  it("checks the token", async () => {
    await json(worker("/claim", { types: ["derive"], limit: 1 }, "wrong"), 401);
    const token = process.env.PHOTOS_WORKER_TOKEN;
    delete process.env.PHOTOS_WORKER_TOKEN;
    await json(worker("/claim", { types: ["derive"], limit: 1 }), 503);
    process.env.PHOTOS_WORKER_TOKEN = token;
  });

  it("claims newest first, applies results once and keeps manual dates", async () => {
    const older = await uploadPhoto(admin, "20230101_100000.jpg");
    const newer = await uploadPhoto(admin, "20240101_100000.jpg");
    await json(call(admin, "PATCH", `/api/photos/assets/${older}`, { takenAt: "2001-01-01T00:00:00" }));
    const jobs = await claim();
    expect(jobs.map((job) => job.assetId)).toEqual([newer, older]);
    expect(await claim()).toEqual([]);
    for (const job of jobs) await json(worker(`/jobs/${job.id}/derive`, result()));
    expect(assetRow(newer)).toMatchObject({ takenAt: "2022-02-02T02:02:02", status: "ready", width: 40 });
    expect(assetRow(older)?.takenAt).toBe("2001-01-01T00:00:00");

    const followUps = await claim();
    expect(followUps.map((job) => job.type)).toEqual(["faces", "faces", "embed", "embed"]);
    await json(worker(`/jobs/${jobs[0].id}/derive`, result({ width: 99 })));
    expect(assetRow(newer)?.width).toBe(40);
    await json(worker(`/jobs/${followUps[0].id}/derive`, result()), 400);
  });

  it("reclaims expired leases, gives up after three attempts and retries", async () => {
    const id = await uploadPhoto(admin, "a.jpg");
    const expire = () => db.update(photoJobs).set({ lockedUntil: "2000-01-01T00:00:00.000Z" }).run();
    const [job] = await claim();
    expire();
    expect((await claim())[0]?.id).toBe(job.id);
    await json(worker(`/jobs/${job.id}/fail`, { error: "boom" }));
    expect((await claim())[0]?.id).toBe(job.id);
    expire();
    expect(await claim()).toEqual([]);
    expect(jobsOf(id)[0]?.status).toBe("failed");
    expect(assetRow(id)?.status).toBe("failed");
    expect(await json(call(admin, "POST", "/api/photos/jobs/retry"))).toEqual({ count: 1 });
    expect(assetRow(id)?.status).toBe("pending");
    const [again] = await claim();
    await json(worker(`/jobs/${again.id}/fail`, { error: "broken", permanent: true }));
    expect(jobsOf(id)[0]?.status).toBe("failed");
  });

  it("ignores results for deleted assets", async () => {
    const id = await uploadPhoto(admin, "a.jpg");
    const [job] = await claim();
    db.delete(photoAssets).where(eq(photoAssets.id, id)).run();
    await json(worker(`/jobs/${job.id}/derive`, result()));
  });

  for (const order of ["image", "video"] as const) {
    it(`pairs a live photo when the ${order} is derived first`, async () => {
      const image = await uploadPhoto(admin, "IMG_1.heic");
      const video = await uploadPhoto(admin, "IMG_1.mov");
      const jobs = await claim(["derive"]);
      const ids = order === "image" ? [image, video] : [video, image];
      for (const assetId of ids) {
        const job = jobs.find((entry) => entry.assetId === assetId);
        await json(worker(`/jobs/${job?.id}/derive`, result({ contentId: "pair" })));
      }
      expect(assetRow(image)?.liveVideoId).toBe(video);
      expect(assetRow(video)?.hiddenByLive).toBe(true);
      expect(jobsOf(video).map((job) => job.type)).toEqual(["derive"]);
      const page = await json<PhotoPage>(call(admin, "GET", "/api/photos/assets"));
      expect(page.assets).toMatchObject([{ id: image, hasLive: true }]);

      const live = await send(admin, "GET", `/assets/${image}/file/live`);
      expect(live.headers.get("content-type")).toBe("video/quicktime");
      writeFileSync(join(photos.storage.derivedDir(video), "video.mp4"), "mp4");
      const derived = await send(admin, "GET", `/assets/${image}/file/live`);
      expect(derived.headers.get("content-type")).toBe("video/mp4");
      expect(derived.headers.get("cache-control")).toContain("immutable");

      await json(call(admin, "POST", "/api/photos/assets/bulk", { ids: [image], action: "trash" }));
      expect(assetRow(video)?.deletedAt).not.toBeNull();
      await json(call(admin, "DELETE", "/api/photos/trash"));
      expect(db.select().from(photoAssets).all()).toHaveLength(0);
    });
  }
});
