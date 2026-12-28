import { beforeEach, describe, expect, it } from "bun:test";
import { writeFileSync } from "node:fs";
import { eq } from "drizzle-orm";
import { photos } from "../context";
import db from "../db/client";
import { photoAssets, photoShares } from "../db/schema";
import { app } from "../index";
import { addAsset } from "../modules/photos/photos-organize-fixtures";
import { json, resetPhotos, shaOf } from "../modules/photos/photos-test-helpers";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { PhotoEvent, PhotoGuestEvent, PhotoPage, PhotoShare, PhotoUploadStart } from "../types/photos";
import { guestLimiter } from "./photos-guest";

let cookie: string;
let userId: number;
let event: PhotoEvent;
let inside: string;
let outside: string;

const guest = (token: string, path = "", method = "GET", body?: RequestInit["body"], type = "application/json") =>
  app.handle(
    new Request(`http://localhost/api/photos-guest/${token}${path}`, {
      method,
      headers: { "cf-connecting-ip": "203.0.113.7", ...(body ? { "Content-Type": type } : {}) },
      body,
    }),
  );

const share = (settings: { allowUpload?: boolean; allowDownload?: boolean; expires?: boolean } = {}) =>
  json<PhotoShare>(
    call(cookie, "PUT", `/api/photos/events/${event.id}/share`, {
      allowUpload: true,
      allowDownload: false,
      expires: true,
      ...settings,
    }),
  );

function writeFiles(id: string) {
  const row = db.select().from(photoAssets).where(eq(photoAssets.id, id)).get();
  if (!row) throw new Error("missing");
  for (const variant of ["original", "screen", "thumb"] as const) {
    const path = photos.storage.variantPath(row, variant);
    photos.storage.prepareParent(path);
    writeFileSync(path, variant);
  }
}

beforeEach(async () => {
  userId = (await setupTestDb()).adminId;
  resetPhotos();
  guestLimiter.reset("ip:203.0.113.7");
  cookie = await login("admin");
  inside = addAsset(userId, "2024-05-01T10:00:00", { lat: 52, lon: 5, originalName: "secret-name.jpg" });
  outside = addAsset(userId, "2024-06-01T10:00:00");
  event = await json<PhotoEvent>(call(cookie, "POST", "/api/photos/events", { title: "Feest", assetIds: [inside] }));
});

describe("sharing", () => {
  it("creates, updates, renews and revokes a link", async () => {
    const first = await share();
    expect(first.token).toMatch(/^[0-9A-Za-z]{24}$/);
    expect(first.expiresAt).not.toBeNull();
    const updated = await share({ allowDownload: true, expires: false });
    expect(updated).toMatchObject({ token: first.token, allowDownload: true, expiresAt: null });
    const renewed = await json<PhotoShare>(call(cookie, "POST", `/api/photos/events/${event.id}/share/renew`));
    expect(renewed.token).not.toBe(first.token);
    await json(guest(first.token), 404);
    await json(guest(renewed.token));
    await json(call(cookie, "DELETE", `/api/photos/events/${event.id}/share`));
    await json(guest(renewed.token), 404);
    expect(await json(call(cookie, "GET", `/api/photos/events/${event.id}/share`))).toBeNull();
    await json(call(await login("tester"), "GET", `/api/photos/events/${event.id}/share`), 404);
  });

  it("rejects expired links and limits guessing", async () => {
    const { token } = await share();
    db.update(photoShares).set({ expiresAt: "2000-01-01T00:00:00.000Z" }).run();
    await json(guest(token), 404);
    for (let attempt = 0; attempt < 29; attempt++) await json(guest(`wrong${attempt}`), 404);
    await json(guest("another"), 429);
  });
});

describe("guest access", () => {
  it("shows only the event and hides names, places and originals", async () => {
    writeFiles(inside);
    writeFiles(outside);
    const { token } = await share();
    expect(await json<PhotoGuestEvent>(guest(token))).toMatchObject({ title: "Feest", owner: "admin", count: 1 });
    const page = await json<PhotoPage>(guest(token, "/assets"));
    expect(page.assets.map((asset) => [asset.id, asset.name, asset.place])).toEqual([[inside, "", null]]);
    const thumb = await guest(token, `/assets/${inside}/file/thumb`);
    expect(await thumb.text()).toBe("thumb");
    expect(thumb.headers.get("content-disposition")).not.toContain("secret");
    await json(guest(token, `/assets/${outside}/file/thumb`), 404);
    await json(guest(token, `/assets/${inside}/file/original`), 403);
    await json(guest(token, `/assets/${inside}/file/screen?download=1`), 403);
  });

  it("downloads a twin when the original may carry a location", async () => {
    writeFiles(inside);
    const { token } = await share({ allowDownload: true });
    const download = await guest(token, `/assets/${inside}/file/original?download=1`);
    expect(await download.text()).toBe("screen");
    expect(download.headers.get("content-disposition")).not.toContain("secret");
    db.update(photoAssets).set({ lat: null, lon: null }).where(eq(photoAssets.id, inside)).run();
    expect(await (await guest(token, `/assets/${inside}/file/original`)).text()).toBe("original");
  });

  it("uploads into the event under the guest name", async () => {
    const { token } = await share();
    const bytes = new TextEncoder().encode("guest photo");
    const start = (guestName: string, extra: Record<string, unknown> = {}) =>
      guest(token, "/uploads", "POST", JSON.stringify({ guestName, name: "g.jpg", size: bytes.length, ...extra }));
    await json(start("   "), 400);
    await json(start("x".repeat(61)), 400);
    const extra = { sha256: shaOf(bytes), eventId: crypto.randomUUID() };
    const started = await json<PhotoUploadStart>(start("Sam", extra));
    if (started.status !== "ready") throw new Error(started.status);
    const chunk = guest(token, `/uploads/${started.uploadId}?offset=0`, "PUT", bytes, "application/octet-stream");
    expect(await json<{ offset: number }>(chunk)).toEqual({ offset: bytes.length });
    const done = await json<{ assetId: string }>(guest(token, `/uploads/${started.uploadId}/finish`, "POST"));
    const stored = db.select().from(photoAssets).where(eq(photoAssets.id, done.assetId)).get();
    expect(stored).toMatchObject({ userId, eventId: event.id, source: "guest", guestName: "Sam" });
    expect(stored?.takenAt).toBe(event.endAt);
  });

  it("refuses uploads when not allowed or over the daily limit", async () => {
    const { token } = await share({ allowUpload: false });
    const body = JSON.stringify({ guestName: "Sam", name: "g.jpg", size: 5 });
    await json(guest(token, "/uploads", "POST", body), 403);
    await share({ allowUpload: true });
    const current = db.select().from(photoShares).get();
    for (let index = 0; index < 500; index++) addAsset(userId, "2024-05-01T11:00:00", { shareId: current?.id });
    await json(guest(token, "/uploads", "POST", body), 429);
  });
});
