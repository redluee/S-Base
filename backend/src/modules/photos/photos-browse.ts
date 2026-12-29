import {
  and,
  count,
  desc,
  eq,
  exists,
  gte,
  inArray,
  isNotNull,
  isNull,
  lt,
  lte,
  ne,
  or,
  type SQL,
  sql,
} from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoFaces } from "../../db/schema";
import { PHOTO_PAGE_MAX } from "../../shared/photos";
import type { PhotoMonth, PhotoPage, PhotoYear } from "../../types/photos";
import { decodeCursor, encodeCursor, toAssets, visibleAssets } from "./photos-records";

export interface PhotoFilters {
  cursor?: string;
  limit?: number;
  eventId?: string;
  placeId?: string;
  personId?: string;
  favorite?: boolean;
  month?: string;
  everydayStart?: string;
  everydayEnd?: string;
  noPlace?: boolean;
}

const DEFAULT_LIMIT = 100;

export class PhotosBrowse {
  list(userId: number, filters: PhotoFilters): PhotoPage {
    return this.page(and(visibleAssets(userId), ...this.conditions(userId, filters)) as SQL, filters);
  }

  trash(userId: number, paging: { cursor?: string; limit?: number }): PhotoPage {
    const deleted = and(
      eq(photoAssets.userId, userId),
      isNotNull(photoAssets.deletedAt),
      eq(photoAssets.hiddenByLive, false),
    );
    return this.page(deleted as SQL, paging);
  }

  months(userId: number): PhotoMonth[] {
    const month = sql<string>`substr(${photoAssets.takenAt}, 1, 7)`;
    return db
      .select({ month, count: count() })
      .from(photoAssets)
      .where(visibleAssets(userId))
      .groupBy(month)
      .orderBy(desc(month))
      .all();
  }

  years(userId: number): PhotoYear[] {
    const year = sql<string>`substr(${photoAssets.takenAt}, 1, 4)`;
    const rows = db
      .select({ year, count: count() })
      .from(photoAssets)
      .where(visibleAssets(userId))
      .groupBy(year)
      .orderBy(desc(year))
      .all();
    const eventYear = sql<string>`substr(${photoEvents.startAt}, 1, 4)`;
    const events = db
      .select({ year: eventYear, count: count() })
      .from(photoEvents)
      .where(and(eq(photoEvents.userId, userId), ne(photoEvents.status, "dismissed")))
      .groupBy(eventYear)
      .all();
    const eventCounts = new Map(events.map((entry) => [entry.year, entry.count]));
    return rows.map((row) => {
      const cover = db
        .select()
        .from(photoAssets)
        .where(and(visibleAssets(userId), gte(photoAssets.takenAt, row.year), lt(photoAssets.takenAt, `${row.year}~`)))
        .orderBy(desc(photoAssets.favorite), desc(photoAssets.takenAt))
        .limit(1)
        .all();
      return { ...row, events: eventCounts.get(row.year) ?? 0, cover: toAssets(cover)[0] ?? null };
    });
  }

  private page(where: SQL, paging: { cursor?: string; limit?: number }): PhotoPage {
    const limit = Math.min(paging.limit ?? DEFAULT_LIMIT, PHOTO_PAGE_MAX);
    const cursor = paging.cursor ? decodeCursor(paging.cursor) : null;
    const after = cursor
      ? or(
          lt(photoAssets.takenAt, cursor.takenAt),
          and(eq(photoAssets.takenAt, cursor.takenAt), lt(photoAssets.id, cursor.id)),
        )
      : undefined;
    const rows = db
      .select()
      .from(photoAssets)
      .where(and(where, after))
      .orderBy(desc(photoAssets.takenAt), desc(photoAssets.id))
      .limit(limit + 1)
      .all();
    const shown = rows.slice(0, limit);
    const last = shown.at(-1);
    return {
      assets: toAssets(shown),
      next: rows.length > limit && last ? encodeCursor(last.takenAt, last.id) : null,
      total: db.select({ value: count() }).from(photoAssets).where(where).get()?.value ?? 0,
    };
  }

  private conditions(userId: number, filters: PhotoFilters): (SQL | undefined)[] {
    const { eventId, placeId, personId, favorite, month, everydayStart, everydayEnd, noPlace } = filters;
    const conditions: (SQL | undefined)[] = [];
    if (eventId) conditions.push(eq(photoAssets.eventId, eventId));
    if (placeId) conditions.push(eq(photoAssets.placeId, placeId));
    if (noPlace) conditions.push(isNull(photoAssets.placeId));
    if (favorite !== undefined) conditions.push(eq(photoAssets.favorite, favorite));
    if (month) conditions.push(gte(photoAssets.takenAt, `${month}-01`), lt(photoAssets.takenAt, `${month}-32`));
    if (personId) {
      const faces = db
        .select({ id: photoFaces.id })
        .from(photoFaces)
        .where(and(eq(photoFaces.assetId, photoAssets.id), eq(photoFaces.personId, personId)));
      conditions.push(exists(faces));
    }
    if (everydayStart) conditions.push(gte(photoAssets.takenAt, everydayStart));
    if (everydayEnd) {
      const end = everydayEnd.length === 10 ? `${everydayEnd}T23:59:59` : everydayEnd;
      conditions.push(lte(photoAssets.takenAt, end));
    }
    if (everydayStart || everydayEnd) {
      const dismissed = db
        .select({ id: photoEvents.id })
        .from(photoEvents)
        .where(and(eq(photoEvents.userId, userId), eq(photoEvents.status, "dismissed")));
      conditions.push(or(isNull(photoAssets.eventId), inArray(photoAssets.eventId, dismissed)));
    }
    return conditions;
  }
}
