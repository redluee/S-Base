import { and, eq, inArray } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { photoAssets, photoEvents, photoPlaces, photoShares } from "../../db/schema";
import { type Cluster, type ClusterPoint, clusterPhotos, findHome, isCasual } from "./photos-cluster";
import { coordinatesOf, wallClockMs } from "./photos-geo";
import { chunks, VISIBLE } from "./photos-load";
import { nowIso, refreshEvents } from "./photos-records";
import { suggestTitle } from "./photos-titles";

const AREA_MARGIN_DEGREES = 0.5;
const DAY_MS = 86_400_000;

interface Row {
  id: string;
  takenAt: string;
  lat: number | null;
  lon: number | null;
  camera: string | null;
  name: string;
  folder: string | null;
  eventId: string | null;
  eventByUser: number;
  createdAt: string;
  placeId: string | null;
}

type EventRow = typeof photoEvents.$inferSelect;

const load = (userId: number) =>
  sqlite
    .query<Row, [number]>(
      `SELECT a.id, a.taken_at AS takenAt, a.lat, a.lon, a.camera, a.original_name AS name, a.folder, a.event_id AS eventId, a.event_by_user AS eventByUser, a.created_at AS createdAt, a.place_id AS placeId FROM photo_assets a WHERE a.user_id = ? AND ${VISIBLE} AND a.status != 'pending' ORDER BY a.taken_at`,
    )
    .all(userId);

const pointOf = (row: Row): ClusterPoint => ({
  id: row.id,
  takenAt: row.takenAt,
  lat: row.lat,
  lon: row.lon,
  casual: isCasual(row),
});

function assign(ids: string[], eventId: string | null): void {
  for (const part of chunks(ids)) {
    db.update(photoAssets).set({ eventId }).where(inArray(photoAssets.id, part)).run();
  }
}

export function rebuildEvents(userId: number): void {
  const rows = load(userId);
  const events = db.select().from(photoEvents).where(eq(photoEvents.userId, userId)).all();
  db.transaction(() => {
    promoteTouched(events, rows);
    joinConfirmed(events, rows);
    reconcile(userId, events, rows);
  });
}

function promoteTouched(events: EventRow[], rows: Row[]): void {
  const touched = new Set(rows.flatMap((row) => (row.eventByUser && row.eventId ? [row.eventId] : [])));
  for (const event of events) {
    if (event.status !== "suggested" || !touched.has(event.id)) continue;
    event.status = "confirmed";
    db.update(photoEvents).set({ status: "confirmed" }).where(eq(photoEvents.id, event.id)).run();
  }
}

function joinConfirmed(events: EventRow[], rows: Row[]): void {
  const confirmed = events.filter((event) => event.status === "confirmed");
  if (confirmed.length === 0) return;
  const areas = new Map<string, { minLat: number; maxLat: number; minLon: number; maxLon: number }>();
  for (const row of rows) {
    const point = row.eventId ? coordinatesOf(row) : null;
    if (!row.eventId || !point) continue;
    const area = areas.get(row.eventId) ?? { minLat: 90, maxLat: -90, minLon: 180, maxLon: -180 };
    area.minLat = Math.min(area.minLat, point.lat);
    area.maxLat = Math.max(area.maxLat, point.lat);
    area.minLon = Math.min(area.minLon, point.lon);
    area.maxLon = Math.max(area.maxLon, point.lon);
    areas.set(row.eventId, area);
  }
  const inside = (row: Row, event: EventRow) => {
    const point = coordinatesOf(row);
    const area = areas.get(event.id);
    if (!point || !area) return true;
    return (
      point.lat >= area.minLat - AREA_MARGIN_DEGREES &&
      point.lat <= area.maxLat + AREA_MARGIN_DEGREES &&
      point.lon >= area.minLon - AREA_MARGIN_DEGREES &&
      point.lon <= area.maxLon + AREA_MARGIN_DEGREES
    );
  };
  const suggested = new Set(events.filter((event) => event.status === "suggested").map((event) => event.id));
  const joined = new Map<string, string[]>();
  for (const row of rows) {
    if (row.eventByUser || (row.eventId && !suggested.has(row.eventId))) continue;
    const event = confirmed.find(
      (candidate) =>
        row.createdAt > candidate.createdAt &&
        row.takenAt >= candidate.startAt &&
        row.takenAt <= candidate.endAt &&
        inside(row, candidate),
    );
    if (!event) continue;
    row.eventId = event.id;
    joined.set(event.id, [...(joined.get(event.id) ?? []), row.id]);
  }
  for (const [eventId, ids] of joined) assign(ids, eventId);
}

function isDismissed(cluster: Cluster, dismissed: EventRow[], times: Map<string, number>): boolean {
  const span = wallClockMs(cluster.endAt) - wallClockMs(cluster.startAt);
  const ranges = dismissed
    .map((event) => ({ from: wallClockMs(event.startAt), to: wallClockMs(event.endAt) }))
    .filter((range) => range.to - range.from <= span * 2 + DAY_MS);
  if (ranges.length === 0) return false;
  const covered = cluster.ids.filter((id) => {
    const time = times.get(id) ?? 0;
    return ranges.some((range) => time >= range.from && time <= range.to);
  }).length;
  return covered * 2 > cluster.ids.length;
}

function reconcile(userId: number, events: EventRow[], rows: Row[]): void {
  const suggested = new Map(events.filter((event) => event.status === "suggested").map((event) => [event.id, event]));
  const dismissed = events.filter((event) => event.status === "dismissed");
  const candidates = rows.filter((row) => !row.eventByUser && (!row.eventId || suggested.has(row.eventId)));
  const home = findHome(rows.map(pointOf));
  const times = new Map(candidates.map((row) => [row.id, wallClockMs(row.takenAt)]));
  const byId = new Map(candidates.map((row) => [row.id, row]));
  const clusters = clusterPhotos(candidates.map(pointOf), home).filter(
    (cluster) => !isDismissed(cluster, dismissed, times),
  );
  const places = new Map(
    db
      .select({ id: photoPlaces.id, name: photoPlaces.name, country: photoPlaces.country })
      .from(photoPlaces)
      .where(eq(photoPlaces.userId, userId))
      .all()
      .map((place) => [place.id, place]),
  );
  const placeOf = (assetId: string) => places.get(byId.get(assetId)?.placeId ?? "");

  const claimed = new Set<string>();
  const kept = new Set<string>();
  const stale: string[] = [];
  const changed = new Set<string | null>();
  for (const cluster of [...clusters].sort((a, b) => b.ids.length - a.ids.length)) {
    const overlaps = new Map<string, number>();
    for (const id of cluster.ids) {
      const current = byId.get(id)?.eventId;
      if (current && !claimed.has(current)) overlaps.set(current, (overlaps.get(current) ?? 0) + 1);
    }
    const match = [...overlaps].sort((a, b) => b[1] - a[1])[0]?.[0];
    const existing = match ? suggested.get(match) : undefined;
    const eventId = existing?.id ?? crypto.randomUUID();
    claimed.add(eventId);
    const values = {
      startAt: cluster.startAt,
      endAt: cluster.endAt,
      title: existing?.titleByUser ? existing.title : suggestTitle(cluster, placeOf),
    };
    if (!existing) {
      db.insert(photoEvents)
        .values({ id: eventId, userId, status: "suggested", createdAt: nowIso(), ...values })
        .run();
    } else if (
      existing.startAt !== values.startAt ||
      existing.endAt !== values.endAt ||
      existing.title !== values.title
    ) {
      db.update(photoEvents).set(values).where(eq(photoEvents.id, eventId)).run();
    }
    for (const id of cluster.ids) kept.add(id);
    const moved = cluster.ids.filter((id) => byId.get(id)?.eventId !== eventId);
    if (moved.length > 0) changed.add(eventId);
    for (const id of moved) changed.add(byId.get(id)?.eventId ?? null);
    assign(moved, eventId);
  }
  for (const row of candidates) {
    if (!row.eventId || kept.has(row.id)) continue;
    stale.push(row.id);
    changed.add(row.eventId);
  }
  assign(stale, null);

  const unclaimed = [...suggested.keys()].filter((id) => !claimed.has(id));
  for (const part of chunks(unclaimed)) {
    const shared = db
      .select({ id: photoShares.eventId })
      .from(photoShares)
      .where(inArray(photoShares.eventId, part))
      .all()
      .map((share) => share.id);
    const removable = part.filter((id) => !shared.includes(id));
    if (removable.length === 0) continue;
    db.delete(photoEvents)
      .where(and(eq(photoEvents.userId, userId), inArray(photoEvents.id, removable)))
      .run();
  }
  refreshEvents(changed);
}
