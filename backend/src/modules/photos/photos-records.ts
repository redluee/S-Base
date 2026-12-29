import { and, eq, inArray, isNull, max, min, type SQL } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoPlaces } from "../../db/schema";
import type { PhotoAsset, PhotoAssetRow } from "../../types/photos";
import { NotFoundError, orNotFound, ValidationError } from "../../utils/errors";

export const nowIso = (): string => new Date().toISOString();

export function ownedAsset(userId: number, id: string): PhotoAssetRow {
  const row = db
    .select()
    .from(photoAssets)
    .where(and(eq(photoAssets.id, id), eq(photoAssets.userId, userId)))
    .get();
  return orNotFound(row, "photos.assetNotFound");
}

export function ownedAssets(userId: number, ids: string[]): PhotoAssetRow[] {
  const unique = [...new Set(ids)];
  if (unique.length === 0) return [];
  const rows = db
    .select()
    .from(photoAssets)
    .where(and(eq(photoAssets.userId, userId), inArray(photoAssets.id, unique)))
    .all();
  if (rows.length !== unique.length) throw new NotFoundError("photos.assetNotFound");
  return rows;
}

export function visibleAssets(userId: number): SQL {
  return and(eq(photoAssets.userId, userId), isNull(photoAssets.deletedAt), eq(photoAssets.hiddenByLive, false)) as SQL;
}

export function toAsset(row: PhotoAssetRow, placeName?: string | null): PhotoAsset {
  return {
    id: row.id,
    kind: row.kind,
    status: row.status,
    name: row.originalName,
    takenAt: row.takenAt,
    width: row.width ?? 1,
    height: row.height ?? 1,
    durationMs: row.durationMs,
    favorite: row.favorite,
    tint: row.tint,
    place: row.placeId && placeName ? { id: row.placeId, name: placeName } : null,
    eventId: row.eventId,
    hasLive: row.hasLive || row.liveVideoId !== null,
    guestName: row.guestName,
    deletedAt: row.deletedAt,
  };
}

export function toAssets(rows: PhotoAssetRow[]): PhotoAsset[] {
  const ids = [...new Set(rows.flatMap((row) => (row.placeId ? [row.placeId] : [])))];
  const places = ids.length
    ? db
        .select({ id: photoPlaces.id, name: photoPlaces.name })
        .from(photoPlaces)
        .where(inArray(photoPlaces.id, ids))
        .all()
    : [];
  const names = new Map(places.map((place) => [place.id, place.name]));
  return rows.map((row) => toAsset(row, row.placeId ? names.get(row.placeId) : null));
}

export function encodeCursor(takenAt: string, id: string): string {
  return Buffer.from(`${takenAt}|${id}`).toString("base64url");
}

export function decodeCursor(cursor: string): { takenAt: string; id: string } {
  const [takenAt, id, ...rest] = Buffer.from(cursor, "base64url").toString("utf8").split("|");
  if (!takenAt || !id || rest.length > 0) throw new ValidationError("common.invalidRequest");
  return { takenAt, id };
}

export function withLivePartners(rows: PhotoAssetRow[]): PhotoAssetRow[] {
  const have = new Set(rows.map((row) => row.id));
  const partnerIds = rows.flatMap((row) => (row.liveVideoId && !have.has(row.liveVideoId) ? [row.liveVideoId] : []));
  if (partnerIds.length === 0) return rows;
  return [...rows, ...db.select().from(photoAssets).where(inArray(photoAssets.id, partnerIds)).all()];
}

export function refreshEvents(eventIds: Iterable<string | null>): void {
  for (const eventId of new Set(eventIds)) if (eventId) refreshEvent(eventId);
}

function refreshEvent(eventId: string): void {
  const event = db.select().from(photoEvents).where(eq(photoEvents.id, eventId)).get();
  if (!event) return;
  const members = db.select({ id: photoAssets.id }).from(photoAssets).where(eq(photoAssets.eventId, eventId)).all();
  if (members.length === 0 && event.status === "suggested") {
    db.delete(photoEvents).where(eq(photoEvents.id, eventId)).run();
    return;
  }
  const span = db
    .select({ start: min(photoAssets.takenAt), end: max(photoAssets.takenAt) })
    .from(photoAssets)
    .where(and(eq(photoAssets.eventId, eventId), isNull(photoAssets.deletedAt), eq(photoAssets.hiddenByLive, false)))
    .get();
  const coverGone = event.coverId !== null && !members.some((member) => member.id === event.coverId);
  db.update(photoEvents)
    .set({
      startAt: span?.start ?? event.startAt,
      endAt: span?.end ?? event.endAt,
      coverId: coverGone ? null : event.coverId,
    })
    .where(eq(photoEvents.id, eventId))
    .run();
}
