import { beforeEach, describe, expect, it } from "bun:test";
import { existsSync } from "node:fs";
import { eq } from "drizzle-orm";
import { photos } from "../context";
import db from "../db/client";
import {
  photoAssets,
  photoDevices,
  photoEvents,
  photoPlaces,
  photoTombstones,
  photoUploads,
  users,
} from "../db/schema";
import { runPhotosMaintenance } from "../modules/photos/photos-maintenance";
import {
  json,
  putChunk,
  resetPhotos,
  send,
  shaOf,
  startUpload,
  uploadPhoto,
} from "../modules/photos/photos-test-helpers";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { PhotoDetail, PhotoPage, PhotoStatus, PhotoUploadStart } from "../types/photos";

let admin: string;
let tester: string;
let adminId: number;

const get = <T>(cookie: string, path: string, status = 200) =>
  json<T>(call(cookie, "GET", `/api/photos${path}`), status);
const bulk = (cookie: string, ids: string[], action: string, extra: Record<string, unknown> = {}) =>
  call(cookie, "POST", "/api/photos/assets/bulk", { ids, action, ...extra });
const assetRow = (id: string) => db.select().from(photoAssets).where(eq(photoAssets.id, id)).get();
const bytesOf = (value: string) => new TextEncoder().encode(value);

async function ready(res: Promise<Response>) {
  const body = await json<PhotoUploadStart>(res);
  if (body.status !== "ready") throw new Error(body.status);
  return body;
}

async function pairDevice(cookie: string, ip = crypto.randomUUID()) {
  const { code } = await json<{ code: string }>(call(cookie, "POST", "/api/photos/devices/pairing"));
  const claim = (value: string) =>
    send("", "POST", "/devices/claim", JSON.stringify({ code: value, name: "Telefoon" }), {
      "Content-Type": "application/json",
      "cf-connecting-ip": ip,
    });
  const device = await json<{ token: string; deviceId: string; username: string }>(claim(code.toLowerCase()));
  return { ...device, code, claim, bearer: `Bearer ${device.token}` };
}

beforeEach(async () => {
  adminId = (await setupTestDb()).adminId;
  resetPhotos();
  admin = await login("admin");
  tester = await login("tester");
});

describe("photo uploads", () => {
  it("requires authentication", async () => {
    await get("", "/assets", 401);
    await json(startUpload("", { name: "a.jpg", size: 1 }), 401);
    await json(startUpload("Bearer nope", { name: "a.jpg", size: 1 }), 401);
  });

  it("resumes, rejects a wrong offset and overflow, and stores the original", async () => {
    const bytes = bytesOf("0123456789");
    const input = { name: "IMG_20240713_142233.JPG", size: bytes.length, sha256: shaOf(bytes) };
    const first = await ready(startUpload(admin, input));
    await json(putChunk(admin, first.uploadId, 0, bytes.slice(0, 4)));
    const wrong = await json<{ offset: number }>(putChunk(admin, first.uploadId, 2, bytes.slice(2)), 409);
    expect(wrong.offset).toBe(4);
    await json(putChunk(admin, first.uploadId, 4, bytesOf("toolongtoolong")), 400);
    await json(send(admin, "POST", `/uploads/${first.uploadId}/finish`), 409);
    await json(send(tester, "GET", `/uploads/${first.uploadId}`), 404);

    const again = await ready(startUpload(admin, input));
    expect(again).toMatchObject({ uploadId: first.uploadId, offset: 4 });
    await json(putChunk(admin, first.uploadId, 4, bytes.slice(4)));
    const done = await json<{ status: string; assetId: string }>(
      send(admin, "POST", `/uploads/${first.uploadId}/finish`),
    );
    expect(done.status).toBe("created");

    const row = assetRow(done.assetId);
    expect(row).toMatchObject({ takenAt: "2024-07-13T14:22:33", takenSource: "filename", ext: "jpg" });
    expect(row?.path).toBe(`${adminId}/2024/07/2024-07-13_${done.assetId}.jpg`);
    expect(await Bun.file(photos.storage.originalPath({ path: row?.path ?? "" })).text()).toBe("0123456789");
    expect(await json(startUpload(admin, input))).toEqual({ status: "duplicate", assetId: done.assetId });
    expect(db.select().from(photoUploads).all()).toHaveLength(0);
  });

  it("drops an upload with a hash mismatch and refuses unknown types", async () => {
    const started = await ready(startUpload(admin, { name: "a.png", size: 3, sha256: shaOf("abc") }));
    await json(putChunk(admin, started.uploadId, 0, bytesOf("xyz")));
    const error = await json<{ error: string }>(send(admin, "POST", `/uploads/${started.uploadId}/finish`), 409);
    expect(error.error).toBe("photos.hashMismatch");
    await json(send(admin, "GET", `/uploads/${started.uploadId}`), 404);
    expect(existsSync(photos.storage.uploadPath(started.uploadId))).toBe(false);
    await json(startUpload(admin, { name: "a.exe", size: 3 }), 400);
  });

  it("cancels and cleans stale uploads", async () => {
    const first = await ready(startUpload(admin, { name: "a.png", size: 3 }));
    await json(send(admin, "DELETE", `/uploads/${first.uploadId}`));
    const second = await ready(startUpload(admin, { name: "b.png", size: 3 }));
    await json(putChunk(admin, second.uploadId, 0, bytesOf("ab")));
    await runPhotosMaintenance(photos, new Date(Date.now() + 8 * 86_400_000));
    expect(db.select().from(photoUploads).all()).toHaveLength(0);
    expect(existsSync(photos.storage.uploadPath(second.uploadId))).toBe(false);
  });

  it("dedupes per user, restores trashed web duplicates and respects tombstones", async () => {
    const id = await uploadPhoto(admin, "a.jpg", "same");
    const other = await uploadPhoto(tester, "a.jpg", "same");
    expect(other).not.toBe(id);
    const { bearer } = await pairDevice(admin);
    const input = { name: "a.jpg", size: 4, sha256: shaOf("same") };

    await json(bulk(admin, [id], "trash"));
    expect(await json(startUpload(bearer, input))).toEqual({ status: "duplicate", assetId: id });
    expect(assetRow(id)?.deletedAt).not.toBeNull();
    expect(await json(startUpload(admin, input))).toEqual({ status: "duplicate", assetId: id });
    expect(assetRow(id)?.deletedAt).toBeNull();

    await json(bulk(admin, [id], "trash"));
    await json(bulk(admin, [id], "purge"));
    expect(assetRow(id)).toBeUndefined();
    expect(await json(startUpload(bearer, input))).toEqual({ status: "deleted" });
    const check = await json<{ known: string[] }>(
      call(admin, "POST", "/api/photos/uploads/check", { hashes: [input.sha256, shaOf("new")] }),
    );
    expect(check.known).toEqual([input.sha256]);

    await uploadPhoto(admin, "a.jpg", "same");
    expect(db.select().from(photoTombstones).all()).toHaveLength(0);
  });

  it("adds a photo that is already there to the event it is uploaded into", async () => {
    const id = await uploadPhoto(admin, "again.jpg", "again");
    const eventId = crypto.randomUUID();
    db.insert(photoEvents)
      .values({
        id: eventId,
        userId: adminId,
        title: "Feest",
        startAt: "2026-01-01T00:00:00",
        endAt: "2026-01-01T00:00:00",
        createdAt: "x",
      })
      .run();
    const body = await json<PhotoUploadStart>(
      startUpload(admin, { name: "again.jpg", size: 5, sha256: shaOf("again"), eventId }),
    );
    expect(body).toEqual({ status: "duplicate", assetId: id });
    expect(assetRow(id)).toMatchObject({ eventId, eventByUser: true });
  });

  it("never restores for a guest and hides foreign asset ids", async () => {
    const id = await uploadPhoto(admin, "a.jpg", "same");
    await json(bulk(admin, [id], "trash"));
    const result = photos.uploads.start(
      { userId: adminId, source: "guest", shareId: "share", guestName: "Gast", eventId: null },
      { name: "a.jpg", size: 4, sha256: shaOf("same") },
    );
    expect(result.status).toBe("duplicate");
    expect(result).not.toEqual({ status: "duplicate", assetId: id });
    expect(assetRow(id)?.deletedAt).not.toBeNull();
  });
});

describe("photo library", () => {
  it("pages newest first and keeps users apart", async () => {
    const older = await uploadPhoto(admin, "20230101_100000.jpg");
    const newer = await uploadPhoto(admin, "20240101_100000.jpg");
    const first = await get<PhotoPage>(admin, "/assets?limit=1");
    expect(first).toMatchObject({ total: 2, assets: [{ id: newer, width: 1, height: 1 }] });
    const second = await get<PhotoPage>(admin, `/assets?limit=1&cursor=${first.next}`);
    expect(second.assets.map((a) => a.id)).toEqual([older]);
    expect(second.next).toBeNull();
    expect((await get<PhotoPage>(admin, "/assets?month=2023-01")).total).toBe(1);
    expect((await get<PhotoPage>(admin, "/assets?everydayStart=2024-01-01&everydayEnd=2024-01-01")).total).toBe(1);

    expect((await get<PhotoPage>(tester, "/assets")).total).toBe(0);
    await get(tester, `/assets/${newer}`, 404);
    await get(tester, `/assets/${newer}/file/original`, 404);
    await json(bulk(tester, [newer], "trash"), 404);
    await json(call(tester, "PATCH", `/api/photos/assets/${newer}`, { favorite: true }), 404);
    expect(await get<{ month: string }[]>(admin, "/months")).toEqual([
      { month: "2024-01", count: 1 },
      { month: "2023-01", count: 1 },
    ] as never);
    expect(await get<unknown[]>(admin, "/years")).toMatchObject([{ year: "2024", cover: { id: newer } }, {}]);
    const status = await get<PhotoStatus>(admin, "/status");
    expect(status.assets).toBe(2);
    expect(status.jobs).toEqual([{ type: "derive", status: "queued", count: 2 }]);
  });

  it("edits assets and checks ownership of events and places", async () => {
    const id = await uploadPhoto(admin, "20240101_100000.jpg");
    const edited = await json<PhotoDetail>(
      call(admin, "PATCH", `/api/photos/assets/${id}`, { takenAt: "2020-05-05T05:05:05", favorite: true }),
    );
    expect(edited).toMatchObject({ takenAt: "2020-05-05T05:05:05", favorite: true });
    expect(assetRow(id)?.takenSource).toBe("manual");
    await json(call(admin, "PATCH", `/api/photos/assets/${id}`, { takenAt: "2020-13-05T05:05:05" }), 400);

    const testerId = db.select().from(users).where(eq(users.username, "tester")).get()?.userId ?? 0;
    const event = (userId: number) => ({
      id: crypto.randomUUID(),
      userId,
      title: "",
      startAt: "2000-01-01T00:00:00",
      endAt: "2000-01-01T00:00:00",
      createdAt: "2000-01-01",
    });
    const mine = event(adminId);
    const next = event(adminId);
    const foreign = event(testerId);
    db.insert(photoEvents).values([mine, next, foreign]).run();
    const placeId = crypto.randomUUID();
    db.insert(photoPlaces).values({ id: placeId, userId: testerId, name: "Elders" }).run();

    await json(bulk(admin, [id], "moveToEvent", { eventId: foreign.id }), 404);
    await json(bulk(admin, [id], "setPlace", { placeId }), 404);
    await json(bulk(admin, [id], "moveToEvent"), 400);
    await json(bulk(admin, [id], "moveToEvent", { eventId: mine.id }));
    expect(db.select().from(photoEvents).where(eq(photoEvents.id, mine.id)).get()?.startAt).toBe("2020-05-05T05:05:05");
    await json(bulk(admin, [id], "moveToEvent", { eventId: next.id }));
    expect(db.select().from(photoEvents).where(eq(photoEvents.id, mine.id)).get()).toBeUndefined();
    await json(bulk(admin, [id], "moveToEvent", { eventId: null }));
    expect(assetRow(id)).toMatchObject({ eventId: null, eventByUser: true });
  });

  it("lists, empties and expires the trash", async () => {
    const first = await uploadPhoto(admin, "a.jpg");
    const second = await uploadPhoto(admin, "b.jpg");
    const path = photos.storage.originalPath({ path: assetRow(first)?.path ?? "" });
    await json(bulk(admin, [first], "trash"));
    expect((await get<PhotoPage>(admin, "/trash")).assets.map((a) => a.id)).toEqual([first]);
    expect((await get<PhotoPage>(tester, "/trash")).total).toBe(0);
    await runPhotosMaintenance(photos);
    expect(existsSync(path)).toBe(true);
    await runPhotosMaintenance(photos, new Date(Date.now() + 31 * 86_400_000));
    expect(existsSync(path)).toBe(false);
    expect(assetRow(first)).toBeUndefined();

    await json(bulk(admin, [second], "trash"));
    await json(bulk(admin, [second], "restore"));
    await json(bulk(admin, [second], "trash"));
    expect(await json(call(admin, "DELETE", "/api/photos/trash"))).toEqual({ count: 1 });
    expect(db.select().from(photoTombstones).all()).toHaveLength(2);
  });

  it("serves files with ranges and etags", async () => {
    const id = await uploadPhoto(admin, "vakantie é.jpg", "0123456789");
    const file = (headers: Record<string, string> = {}, query = "") =>
      send(admin, "GET", `/assets/${id}/file/original${query}`, undefined, headers);
    const full = await file();
    expect(full.status).toBe(200);
    expect(full.headers.get("content-type")).toBe("image/jpeg");
    expect(full.headers.get("content-disposition")).toContain('inline; filename="vakantie _.jpg"');
    expect(await full.text()).toBe("0123456789");

    const part = await file({ Range: "bytes=2-4" });
    expect(part.status).toBe(206);
    expect(part.headers.get("content-range")).toBe("bytes 2-4/10");
    expect(await part.text()).toBe("234");
    expect((await file({ Range: "bytes=20-" })).status).toBe(416);
    expect((await file({ "If-None-Match": full.headers.get("etag") ?? "" })).status).toBe(304);
    expect((await file({}, "?download=1")).headers.get("content-disposition")).toStartWith("attachment");
    await get(admin, `/assets/${id}/file/thumb`, 404);
  });
});

describe("photo devices", () => {
  it("pairs once and limits the token to uploads", async () => {
    const device = await pairDevice(admin);
    expect(device.username).toBe("admin");
    await json(device.claim(device.code), 404);
    expect(await json(send(device.bearer, "GET", "/devices/me"))).toMatchObject({ deviceId: device.deviceId });
    await json(send(admin, "GET", "/devices/me"), 401);
    await json(send(device.bearer, "GET", "/assets"), 401);
    await json(send(device.bearer, "GET", "/devices"), 401);
    await json(send(device.bearer, "POST", "/devices/pairing"), 401);

    const id = await uploadPhoto(device.bearer, "a.jpg");
    expect(assetRow(id)?.source).toBe("android");
    expect(db.select().from(photoDevices).get()?.lastSeenAt).not.toBeNull();
    expect(await json<unknown[]>(call(tester, "GET", "/api/photos/devices"))).toEqual([]);
    await json(call(tester, "DELETE", `/api/photos/devices/${device.deviceId}`), 404);

    db.update(users).set({ isPaused: 1 }).where(eq(users.userId, adminId)).run();
    await json(send(device.bearer, "GET", "/devices/me"), 401);
    db.update(users).set({ isPaused: 0 }).where(eq(users.userId, adminId)).run();
    await json(call(admin, "DELETE", `/api/photos/devices/${device.deviceId}`));
    await json(send(device.bearer, "GET", "/devices/me"), 401);
  });

  it("accepts a deleted photo again only when it is picked by hand", async () => {
    const { bearer } = await pairDevice(admin);
    const input = { name: "hand.jpg", size: 4, sha256: shaOf("hand") };
    const id = await uploadPhoto(admin, "hand.jpg", "hand");
    await bulk(admin, [id], "trash");
    expect(await json<PhotoUploadStart>(startUpload(bearer, { ...input, manual: true }))).toMatchObject({
      assetId: id,
    });
    expect(assetRow(id)?.deletedAt).toBeNull();
    await bulk(admin, [id], "trash");
    await bulk(admin, [id], "purge");
    expect(await json<PhotoUploadStart>(startUpload(bearer, input))).toEqual({ status: "deleted" });
    const { uploadId } = await ready(startUpload(bearer, { ...input, manual: true }));
    await json(putChunk(bearer, uploadId, 0, bytesOf("hand")));
    const done = await json<{ status: string }>(send(bearer, "POST", `/uploads/${uploadId}/finish`));
    expect(done.status).toBe("created");
  });

  it("rate limits guessing", async () => {
    const device = await pairDevice(admin);
    for (let i = 0; i < 10; i++) await json(device.claim("WRONGONE"), 404);
    await json(device.claim("WRONGONE"), 429);
  });
});
