import { and, eq, gte, inArray } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoShares } from "../../db/schema";
import type { PhotoEvent } from "../../types/photos";
import { NotFoundError, orNotFound, ValidationError } from "../../utils/errors";
import { type EventRow, eventViews } from "./photos-event-view";
import { chunks } from "./photos-load";
import { nowIso, ownedAssets, refreshEvents, visibleAssets, withLivePartners } from "./photos-records";
import { rebuildEvents } from "./photos-suggest";

export const REBUILD_DELAY_MS = 5000;
export const REBUILD_MAX_WAIT_MS = 60_000;

export interface EventPatch {
  title?: string;
  coverId?: string;
  status?: "confirmed" | "dismissed";
}

export class PhotosEvents {
  private readonly pending = new Map<number, { timer: Timer; since: number }>();

  schedule(assetId: string): void {
    const asset = db.select({ userId: photoAssets.userId }).from(photoAssets).where(eq(photoAssets.id, assetId)).get();
    if (!asset) return;
    const queued = this.pending.get(asset.userId);
    const since = queued?.since ?? Date.now();
    if (queued) clearTimeout(queued.timer);
    const delay = Math.max(0, Math.min(REBUILD_DELAY_MS, since + REBUILD_MAX_WAIT_MS - Date.now()));
    const timer = setTimeout(() => {
      this.pending.delete(asset.userId);
      try {
        this.rebuild(asset.userId);
      } catch (error) {
        console.error("[Photos] clustering failed:", error);
      }
    }, delay);
    timer.unref();
    this.pending.set(asset.userId, { timer, since });
  }

  rebuild(userId: number): void {
    rebuildEvents(userId);
  }

  get(userId: number, id: string): PhotoEvent {
    return this.view(userId, this.owned(userId, id));
  }

  create(userId: number, input: { title: string; assetIds: string[] }): PhotoEvent {
    const rows = withLivePartners(ownedAssets(userId, input.assetIds).filter((row) => !row.deletedAt));
    if (rows.length === 0) throw new ValidationError("photos.eventEmpty");
    const times = rows.map((row) => row.takenAt).sort();
    const title = input.title.trim();
    const id = crypto.randomUUID();
    db.transaction(() => {
      db.insert(photoEvents)
        .values({
          id,
          userId,
          title,
          titleByUser: title !== "",
          status: "confirmed",
          startAt: times[0],
          endAt: times[times.length - 1],
          createdAt: nowIso(),
        })
        .run();
      this.move(
        rows.map((row) => row.id),
        id,
      );
    });
    refreshEvents([...rows.map((row) => row.eventId), id]);
    return this.get(userId, id);
  }

  update(userId: number, id: string, patch: EventPatch): PhotoEvent {
    const event = this.owned(userId, id);
    const changes: Partial<EventRow> = {};
    if (patch.title !== undefined) {
      changes.title = patch.title.trim();
      changes.titleByUser = true;
      changes.status = "confirmed";
    }
    if (patch.coverId !== undefined) {
      const cover = db
        .select({ id: photoAssets.id })
        .from(photoAssets)
        .where(and(visibleAssets(userId), eq(photoAssets.id, patch.coverId), eq(photoAssets.eventId, id)))
        .get();
      orNotFound(cover, "photos.assetNotFound");
      changes.coverId = patch.coverId;
      changes.status = "confirmed";
    }
    if (patch.status) changes.status = patch.status;
    if (Object.keys(changes).length > 0) db.update(photoEvents).set(changes).where(eq(photoEvents.id, id)).run();
    if (changes.status !== "dismissed") return this.get(userId, id);
    this.dismiss(id);
    return this.view(userId, { ...event, ...changes });
  }

  remove(userId: number, id: string): { success: true } {
    this.owned(userId, id);
    this.dismiss(id);
    return { success: true };
  }

  merge(userId: number, id: string, otherId: string): PhotoEvent {
    if (id === otherId) throw new ValidationError("photos.mergeSameEvent");
    const target = this.owned(userId, id);
    const other = this.owned(userId, otherId);
    db.transaction(() => {
      db.update(photoAssets).set({ eventId: id, eventByUser: true }).where(eq(photoAssets.eventId, otherId)).run();
      db.delete(photoEvents).where(eq(photoEvents.id, otherId)).run();
      db.update(photoEvents)
        .set({
          status: "confirmed",
          title: target.title || other.title,
          titleByUser: target.title ? target.titleByUser : other.titleByUser,
          startAt: target.startAt < other.startAt ? target.startAt : other.startAt,
          endAt: target.endAt > other.endAt ? target.endAt : other.endAt,
        })
        .where(eq(photoEvents.id, id))
        .run();
    });
    refreshEvents([id]);
    return this.get(userId, id);
  }

  split(userId: number, id: string, at: string): PhotoEvent[] {
    const event = this.owned(userId, id);
    const members = and(visibleAssets(userId), eq(photoAssets.eventId, id));
    const later = db
      .select({ id: photoAssets.id })
      .from(photoAssets)
      .where(and(members, gte(photoAssets.takenAt, at)))
      .all();
    const total = db.select({ id: photoAssets.id }).from(photoAssets).where(members).all().length;
    if (later.length === 0 || later.length === total) throw new ValidationError("photos.splitEmptySide");
    const newId = crypto.randomUUID();
    db.transaction(() => {
      db.insert(photoEvents)
        .values({ ...event, id: newId, status: "confirmed", startAt: at, coverId: null, createdAt: nowIso() })
        .run();
      db.update(photoAssets)
        .set({ eventId: newId, eventByUser: true })
        .where(and(eq(photoAssets.eventId, id), gte(photoAssets.takenAt, at)))
        .run();
      db.update(photoAssets).set({ eventByUser: true }).where(eq(photoAssets.eventId, id)).run();
      db.update(photoEvents).set({ status: "confirmed" }).where(eq(photoEvents.id, id)).run();
    });
    refreshEvents([id, newId]);
    return [this.get(userId, id), this.get(userId, newId)];
  }

  owned(userId: number, id: string): EventRow {
    const row = db
      .select()
      .from(photoEvents)
      .where(and(eq(photoEvents.id, id), eq(photoEvents.userId, userId)))
      .get();
    if (!row || row.status === "dismissed") throw new NotFoundError("photos.eventNotFound");
    return row;
  }

  confirm(id: string): void {
    db.update(photoEvents).set({ status: "confirmed" }).where(eq(photoEvents.id, id)).run();
  }

  private view(userId: number, row: EventRow): PhotoEvent {
    return eventViews(userId, [row])[0];
  }

  private move(assetIds: string[], eventId: string): void {
    for (const part of chunks(assetIds)) {
      db.update(photoAssets).set({ eventId, eventByUser: true }).where(inArray(photoAssets.id, part)).run();
    }
  }

  private dismiss(id: string): void {
    db.transaction(() => {
      db.update(photoAssets).set({ eventId: null, eventByUser: false }).where(eq(photoAssets.eventId, id)).run();
      db.delete(photoShares).where(eq(photoShares.eventId, id)).run();
      db.update(photoEvents).set({ status: "dismissed", coverId: null }).where(eq(photoEvents.id, id)).run();
    });
  }
}
