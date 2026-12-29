import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { dashboard, photos } from "../context";
import db from "../db/client";
import { photoAssets, photoEvents, photoFaces, photoPeople } from "../db/schema";
import { addAsset, addSeries, encodeVector } from "../modules/photos/photos-organize-fixtures";
import { json, resetPhotos } from "../modules/photos/photos-test-helpers";
import { call, login } from "../test-http";
import { REVIEW_BATCH } from "../modules/photos/photos-people";
import { setupTestDb } from "../test-utils";
import type {
  PhotoEvent,
  PhotoFaceReviews,
  PhotoFlashback,
  PhotoMapPlace,
  PhotoPerson,
  PhotoPlace,
  PhotoSearchResult,
  PhotoTimeline,
} from "../types/photos";

let cookie: string;
let other: string;
let userId: number;

const get = <T>(path: string, status = 200, as = cookie) => json<T>(call(as, "GET", `/api/photos${path}`), status);
const send = <T>(method: string, path: string, body?: unknown, status = 200, as = cookie) =>
  json<T>(call(as, method, `/api/photos${path}`, body), status);
const events = () => db.select().from(photoEvents).where(eq(photoEvents.userId, userId)).all();
const eventOf = (assetId: string) =>
  db.select().from(photoAssets).where(eq(photoAssets.id, assetId)).get()?.eventId ?? null;

beforeEach(async () => {
  userId = (await setupTestDb()).adminId;
  resetPhotos();
  db.delete(photoPeople).run();
  cookie = await login("admin");
  other = await login("tester");
});

describe("event suggestions", () => {
  it("keeps the event when clustering again and lets it grow", () => {
    const first = addSeries(userId, "2024-03-01T18:00:00", 12, 10);
    photos.events.rebuild(userId);
    const [event] = events();
    expect(event).toMatchObject({ status: "suggested", startAt: "2024-03-01T18:00:00" });
    const late = addAsset(userId, "2024-03-01T20:30:00");
    photos.events.rebuild(userId);
    expect(events()).toHaveLength(1);
    expect(eventOf(late)).toBe(event.id);
    expect(eventOf(first[0])).toBe(event.id);
  });

  it("does not suggest a dismissed event again", async () => {
    const ids = addSeries(userId, "2024-03-01T18:00:00", 12, 10);
    photos.events.rebuild(userId);
    const [event] = events();
    await send("PATCH", `/events/${event.id}`, { status: "dismissed" });
    addAsset(userId, "2024-03-01T20:30:00");
    photos.events.rebuild(userId);
    expect(events().map((row) => row.status)).toEqual(["dismissed"]);
    expect(eventOf(ids[0])).toBeNull();
    await get(`/events/${event.id}`, 404);
  });

  it("leaves a confirmed event alone apart from new photos inside its period", async () => {
    const ids = addSeries(userId, "2024-03-01T18:00:00", 12, 10, { createdAt: "2024-03-02T00:00:00.000Z" });
    photos.events.rebuild(userId);
    const [event] = events();
    const renamed = await send<PhotoEvent>("PATCH", `/events/${event.id}`, { title: "Feest" });
    expect(renamed).toMatchObject({ status: "confirmed", title: "Feest", count: 12 });
    db.update(photoEvents).set({ createdAt: "2024-04-01T00:00:00.000Z" }).where(eq(photoEvents.id, event.id)).run();
    const fresh = addAsset(userId, "2024-03-01T18:05:00");
    const outside = addAsset(userId, "2024-03-03T18:05:00");
    await send("POST", "/assets/bulk", { ids: [ids[3]], action: "moveToEvent", eventId: null });
    photos.events.rebuild(userId);
    expect(eventOf(fresh)).toBe(event.id);
    expect(eventOf(outside)).toBeNull();
    expect(eventOf(ids[3])).toBeNull();
    expect(events()).toMatchObject([{ id: event.id, title: "Feest" }]);
  });

  it("titles a trip after its places", () => {
    for (let day = 1; day <= 9; day++) addAsset(userId, `2024-01-0${day}T09:00:00`, { lat: 52.09, lon: 5.12 });
    const rome = addSeries(userId, "2024-07-01T10:00:00", 5, 30, { lat: 41.9, lon: 12.5 });
    const venice = addSeries(userId, "2024-07-02T18:00:00", 5, 30, { lat: 45.44, lon: 12.33 });
    for (const id of [...rome, ...venice]) photos.places.locate(id);
    photos.events.rebuild(userId);
    expect(events()).toMatchObject([{ title: "Rome, Venetië" }]);
  });

  it("merges and splits", async () => {
    const early = addSeries(userId, "2024-03-01T10:00:00", 3, 10);
    const late = addSeries(userId, "2024-04-01T10:00:00", 3, 10);
    const a = await send<PhotoEvent>("POST", "/events", { title: "A", assetIds: early });
    const b = await send<PhotoEvent>("POST", "/events", { title: "B", assetIds: late });
    const merged = await send<PhotoEvent>("POST", `/events/${a.id}/merge`, { otherId: b.id });
    expect(merged).toMatchObject({ count: 6, endAt: "2024-04-01T10:20:00", title: "A" });
    const parts = await send<PhotoEvent[]>("POST", `/events/${a.id}/split`, { at: "2024-04-01T00:00:00" });
    expect(parts.map((part) => part.count)).toEqual([3, 3]);
    await send("POST", `/events/${a.id}/split`, { at: "2030-01-01T00:00:00" }, 400);
    await get(`/events/${a.id}`, 404, other);
    await send("POST", "/events", { title: "x", assetIds: early }, 404, other);
  });
});

describe("timeline", () => {
  it("interleaves events with everyday stretches and pages through them", async () => {
    const all: string[] = [];
    for (let month = 0; month < 30; month++) {
      const day = new Date(Date.UTC(2022, month, 5, 12)).toISOString().slice(0, 7);
      const members = addSeries(userId, `${day}-05T12:00:00`, 10, 1);
      await send("POST", "/events", { title: `E${month}`, assetIds: members });
      all.push(...members, addAsset(userId, `${day}-20T12:00:00`), addAsset(userId, `${day}-01T12:00:00`));
    }
    const chapters: PhotoTimeline["chapters"] = [];
    let cursor: string | null = "";
    let pages = 0;
    while (cursor !== null) {
      const page: PhotoTimeline = await get<PhotoTimeline>(`/timeline${cursor ? `?cursor=${cursor}` : ""}`);
      expect(page.chapters.length).toBeLessThanOrEqual(20);
      chapters.push(...page.chapters);
      cursor = page.next;
      pages++;
    }
    expect(pages).toBeGreaterThan(2);
    const total = chapters.reduce((sum, item) => sum + (item.type === "event" ? item.event.count : item.count), 0);
    expect(total).toBe(all.length);
    const starts = chapters.map((item) => (item.type === "event" ? item.event.startAt : item.startAt));
    expect(starts).toEqual([...starts].sort().reverse());
    expect(new Set(starts).size).toBe(starts.length);
    const event = chapters.find((item) => item.type === "event");
    expect(event?.preview).toHaveLength(8);
  });
});

describe("flashbacks", () => {
  it("shows the same day in earlier years and events of this week", async () => {
    addSeries(userId, "2023-06-14T10:00:00", 3, 10);
    addAsset(userId, "2021-06-15T10:00:00");
    addAsset(userId, "2024-06-20T10:00:00");
    const trip = addSeries(userId, "2022-06-12T10:00:00", 2, 10);
    await send("POST", "/events", { title: "Weekendje", assetIds: trip });
    const found = await get<PhotoFlashback[]>("/flashbacks?date=2025-06-14");
    expect(found.map((item) => [item.kind, item.yearsAgo, item.assets.length])).toEqual([
      ["day", 2, 3],
      ["event", 3, 2],
      ["day", 4, 1],
    ]);
    expect(found[1]).toMatchObject({ title: "Weekendje" });
    expect((await get<PhotoFlashback[]>("/flashbacks?date=2025-06-17")).map((item) => item.kind)).toEqual([]);
    await get("/flashbacks?date=2025-02-30", 400);
  });
});

describe("places", () => {
  it("prefers a custom place nearby and keeps manual choices", async () => {
    const home = await send<PhotoPlace>("POST", "/places", { name: "Thuis", lat: 52.09, lon: 5.12, custom: true });
    const near = addAsset(userId, "2024-01-01T10:00:00", { lat: 52.0905, lon: 5.1205 });
    const far = addAsset(userId, "2024-01-02T10:00:00", { lat: 48.8566, lon: 2.3522 });
    photos.places.locate(near);
    photos.places.locate(far);
    const list = await get<PhotoMapPlace[]>("/places");
    expect(list.map((place) => place.name).sort()).toEqual(["Parijs", "Thuis"]);
    expect(list.find((place) => place.name === "Parijs")).toMatchObject({ country: "Frankrijk", count: 1 });
    const again = await send<PhotoPlace>("POST", "/places", { name: "thuis", lat: 52.09, lon: 5.12, custom: true });
    expect(again.id).toBe(home.id);
    const found = await get<PhotoPlace[]>("/places/search?q=venet");
    expect(found[0]).toMatchObject({ id: null, name: "Venetië", country: "Italië" });
    await send("DELETE", `/places/${home.id}`);
    const relocated = db.select().from(photoAssets).where(eq(photoAssets.id, near)).get();
    expect(relocated?.placeId).not.toBeNull();
    await send("PATCH", `/places/${list[0].id}`, { name: "x" }, 404, other);
  });
});

describe("faces", () => {
  const face = (vector: number[], quality = 0.9) => ({
    x: 0.1,
    y: 0.1,
    w: 0.2,
    h: 0.2,
    score: 0.99,
    quality,
    embedding: encodeVector(vector),
  });
  const see = (vector: number[], day = 1) => {
    const assetId = addAsset(userId, `2024-05-${String(day).padStart(2, "0")}T10:00:00`);
    photos.faces.store(assetId, [face(vector)]);
    const row = db.select().from(photoFaces).where(eq(photoFaces.assetId, assetId)).get();
    if (!row) throw new Error("no face");
    return row;
  };
  const current = (id: string) => db.select().from(photoFaces).where(eq(photoFaces.id, id)).get();

  it("clusters unknown faces and shows them from three", async () => {
    see([1, 0, 0, 0]);
    see([0.99, 0.1, 0, 0]);
    expect(await get<PhotoPerson[]>("/people")).toEqual([]);
    see([0.98, 0, 0.1, 0]);
    see([0, 0, 0, 1]);
    const [person] = await get<PhotoPerson[]>("/people");
    expect(person).toMatchObject({ name: null, count: 3 });
  });

  it("asks about a sibling instead of guessing, and remembers the answer", async () => {
    const anna = see([1, 0, 0, 0], 1);
    await send("PUT", `/faces/${anna.id}/person`, { name: "Anna" });
    const bea = see([0.6, 0.8, 0, 0], 2);
    await send("PUT", `/faces/${bea.id}/person`, { name: "Bea" });
    const [first, second] = await get<PhotoPerson[]>("/people");
    expect([first.name, second.name].sort()).toEqual(["Anna", "Bea"]);

    const between = see([0.89, 0.45, 0, 0], 3);
    expect(current(between.id)).toMatchObject({ personId: null, assignment: "none" });
    const { questions, remaining } = await get<PhotoFaceReviews>("/people/review");
    const [question] = questions;
    expect(remaining).toBe(1);
    expect(question).toMatchObject({ face: { id: between.id, takenAt: "2024-05-03T10:00:00" } });
    expect(await get<PhotoFaceReviews>(`/people/review?skip=${between.id}`)).toEqual({ questions: [], remaining: 0 });

    await send("POST", `/faces/${between.id}/answer`, { personId: question.person.id, same: false });
    expect(current(between.id)?.personId).not.toBe(question.person.id);

    const clear = see([0.99, -0.1, 0, 0], 4);
    expect(current(clear.id)).toMatchObject({ assignment: "auto" });
  });

  it("hands out the next questions together and counts all of them", async () => {
    const total = REVIEW_BATCH + 2;
    const anna = see([1, 0, 0, 0], 1);
    await send("PUT", `/faces/${anna.id}/person`, { name: "Anna" });
    for (let i = 0; i < total; i++) see([0.36, 0.933, 0, 0], i + 2);
    const { questions, remaining } = await get<PhotoFaceReviews>("/people/review");
    expect(remaining).toBe(total);
    expect(new Set(questions.map((question) => question.face.id)).size).toBe(REVIEW_BATCH);
  });

  it("never puts one person twice in a photo and keeps confirmed faces on a new run", async () => {
    const anna = see([1, 0, 0, 0]);
    await send("PUT", `/faces/${anna.id}/person`, { name: "Anna" });
    const personId = current(anna.id)?.personId ?? "";
    const assetId = addAsset(userId, "2024-05-09T10:00:00");
    photos.faces.store(assetId, [face([1, 0.05, 0, 0]), { ...face([1, 0, 0.05, 0]), x: 0.6 }]);
    const rows = db.select().from(photoFaces).where(eq(photoFaces.assetId, assetId)).all();
    expect(rows.filter((row) => row.personId === personId)).toHaveLength(1);

    photos.faces.store(anna.assetId, []);
    expect(current(anna.id)).toMatchObject({ personId, assignment: "confirmed" });
    const unconfirmed = rows.find((row) => row.personId === personId);
    photos.faces.store(assetId, [face([1, 0.05, 0, 0])]);
    expect(current(unconfirmed?.id ?? "")).toBeDefined();
    expect(db.select().from(photoFaces).where(eq(photoFaces.assetId, assetId)).all()).toHaveLength(1);
  });

  it("merges people and hides another user's faces", async () => {
    const a = see([1, 0, 0, 0], 1);
    const b = see([0, 1, 0, 0], 2);
    await send("PUT", `/faces/${a.id}/person`, { name: "Anna" });
    await send("PUT", `/faces/${b.id}/person`, { name: "Anna 2" });
    const [first, second] = await get<PhotoPerson[]>("/people");
    const merged = await send<PhotoPerson>("POST", `/people/${first.id}/merge`, { otherId: second.id });
    expect(merged.count).toBe(2);
    expect(await get<PhotoPerson[]>("/people")).toHaveLength(1);
    await send("PUT", `/faces/${a.id}/person`, { personId: null }, 404, other);
    await send("PATCH", `/people/${first.id}`, { name: "x" }, 404, other);
  });
});

describe("search", () => {
  it("filters on parsed parts and ranks the rest with the image model", async () => {
    photos.search.embed = async () => new Float32Array([1, 0]);
    const car = addAsset(userId, "2023-07-01T10:00:00", { colors: ["rood"] });
    const boat = addAsset(userId, "2023-07-02T10:00:00", { colors: ["rood"] });
    const blue = addAsset(userId, "2023-07-03T10:00:00", { colors: ["blauw"] });
    photos.index.putImage(car, encodeVector([1, 0]));
    photos.index.putImage(boat, encodeVector([0, 1]));
    photos.index.putImage(blue, encodeVector([1, 0]));
    const found = await get<PhotoSearchResult>("/search?q=rode%20auto%202023");
    expect(found.assets.map((asset) => asset.id)).toEqual([car]);
    expect(found.semantic).toBe(true);
    expect(found.chips.map((chip) => chip.kind)).toEqual(["color", "date", "content"]);
  });

  it("falls back to labels without the worker", async () => {
    photos.search.embed = async () => null;
    const dog = addAsset(userId, "2023-07-01T10:00:00", { labels: [{ nl: "hond", en: "dog" }] });
    addAsset(userId, "2023-07-02T10:00:00");
    const found = await get<PhotoSearchResult>("/search?q=honden");
    expect(found).toMatchObject({ semantic: false, assets: [{ id: dog }] });
  });
});

describe("dashboard glance", () => {
  it("counts photos and suggestions", () => {
    addSeries(userId, "2024-03-01T18:00:00", 12, 10);
    photos.events.rebuild(userId);
    expect(dashboard.glances(userId, ["photos"]).photos).toMatchObject({
      assets: 12,
      suggestions: 1,
      latest: { count: 12, title: "" },
    });
  });
});
