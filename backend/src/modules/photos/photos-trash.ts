import { and, eq, inArray, isNotNull, lt } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoTombstones } from "../../db/schema";
import { PHOTO_TRASH_DAYS } from "../../shared/photos";
import type { PhotoAssetRow } from "../../types/photos";
import type { PhotosIndex } from "./photos-index";
import { nowIso, ownedAssets, refreshEvents, withLivePartners } from "./photos-records";
import type { PhotosStorage } from "./photos-storage";

export type PhotoTrashAction = "trash" | "restore" | "purge";

export class PhotosTrash {
  constructor(
    readonly storage: PhotosStorage,
    readonly index: PhotosIndex,
  ) {}

  async bulk(userId: number, ids: string[], action: PhotoTrashAction): Promise<{ count: number }> {
    const rows = ownedAssets(userId, ids).filter((row) => (action === "trash" ? !row.deletedAt : !!row.deletedAt));
    if (action === "purge") {
      await this.purge(rows);
    } else if (rows.length > 0) {
      const targets = withLivePartners(rows);
      db.update(photoAssets)
        .set({ deletedAt: action === "trash" ? nowIso() : null })
        .where(
          inArray(
            photoAssets.id,
            targets.map((row) => row.id),
          ),
        )
        .run();
      refreshEvents(targets.map((row) => row.eventId));
    }
    return { count: rows.length };
  }

  async empty(userId: number): Promise<{ count: number }> {
    const rows = db
      .select()
      .from(photoAssets)
      .where(and(eq(photoAssets.userId, userId), isNotNull(photoAssets.deletedAt)))
      .all();
    await this.purge(rows);
    return { count: rows.filter((row) => !row.hiddenByLive).length };
  }

  async purgeExpired(now = new Date()): Promise<number> {
    const before = new Date(now.getTime() - PHOTO_TRASH_DAYS * 86_400_000).toISOString();
    const rows = db.select().from(photoAssets).where(lt(photoAssets.deletedAt, before)).all();
    await this.purge(rows);
    return rows.length;
  }

  private async purge(rows: PhotoAssetRow[]): Promise<void> {
    if (rows.length === 0) return;
    this.storage.ensureReady();
    const targets = withLivePartners(rows);
    db.transaction(() => {
      for (const row of targets) {
        const deletedAt = nowIso();
        db.insert(photoTombstones)
          .values({ userId: row.userId, sha256: row.sha256, deletedAt })
          .onConflictDoUpdate({ target: [photoTombstones.userId, photoTombstones.sha256], set: { deletedAt } })
          .run();
        db.delete(photoAssets).where(eq(photoAssets.id, row.id)).run();
      }
    });
    refreshEvents(targets.map((row) => row.eventId));
    for (const row of targets) {
      try {
        await this.storage.removeAsset(row);
        this.index.removeAsset(row.id);
      } catch (error) {
        console.error(`Failed to remove files of photo ${row.id}`, error);
      }
    }
  }
}
