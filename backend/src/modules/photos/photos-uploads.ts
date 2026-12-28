import { renameSync } from "node:fs";
import { basename } from "node:path";
import { type AnyColumn, and, eq, inArray, isNull, lt } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoTombstones, photoUploads } from "../../db/schema";
import { PHOTO_CHUNK_BYTES, type PhotoSource, photoExtension, photoKindOf } from "../../shared/photos";
import type { PhotoAssetRow, PhotoUploadDone, PhotoUploadStart } from "../../types/photos";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import type { PhotosJobs } from "./photos-jobs";
import { nowIso, refreshEvents, withLivePartners } from "./photos-records";
import type { PhotosStorage } from "./photos-storage";
import { localDateTime, takenAtFromName, within } from "./photos-uploads-dates";
import { PhotoUploadFiles } from "./photos-uploads-files";

export interface PhotoUploadContext {
  userId: number;
  source: PhotoSource;
  shareId?: string | null;
  guestName?: string | null;
  eventId?: string | null;
  manual?: boolean;
}

export interface PhotoUploadInput {
  name: string;
  size: number;
  sha256?: string;
  modifiedAt?: string;
  folder?: string;
}

type UploadRow = typeof photoUploads.$inferSelect;

const STALE_MS = 7 * 24 * 60 * 60 * 1000;
const INTERACTIVE_PRIORITY = 10;

const tombstoned = (userId: number, sha256: string) =>
  and(eq(photoTombstones.userId, userId), eq(photoTombstones.sha256, sha256));

export class PhotosUploads {
  private readonly files: PhotoUploadFiles;

  constructor(
    readonly storage: PhotosStorage,
    readonly jobs: PhotosJobs,
  ) {
    this.files = new PhotoUploadFiles(storage);
  }

  start(context: PhotoUploadContext, input: PhotoUploadInput): PhotoUploadStart {
    const name = basename(input.name.replaceAll("\\", "/"));
    if (!photoKindOf(name)) throw new ValidationError("photos.unsupportedType");
    this.storage.ensureReady();
    if (context.eventId) this.ownedEvent(context.userId, context.eventId);

    if (input.sha256) {
      const known = this.known(context, context.manual ? "web" : context.source, input.sha256);
      if (known) return known;
    }

    const resumable = this.resumable(context, name, input);
    const uploadId = resumable?.id ?? crypto.randomUUID();
    const offset = resumable ? this.files.written(uploadId) : 0;
    this.storage.ensureSpace(input.size - offset);
    if (!resumable) {
      db.insert(photoUploads)
        .values({
          id: uploadId,
          userId: context.userId,
          name,
          size: input.size,
          sha256: input.sha256 ?? null,
          modifiedAt: input.modifiedAt ?? null,
          folder: input.folder ?? null,
          source: context.source,
          eventId: context.eventId ?? null,
          shareId: context.shareId ?? null,
          guestName: context.guestName ?? null,
          createdAt: nowIso(),
        })
        .run();
    }
    return { status: "ready", uploadId, offset, chunkBytes: PHOTO_CHUNK_BYTES };
  }

  check(userId: number, hashes: string[]): string[] {
    if (hashes.length === 0) return [];
    const assets = db
      .select({ sha256: photoAssets.sha256 })
      .from(photoAssets)
      .where(and(eq(photoAssets.userId, userId), inArray(photoAssets.sha256, hashes)))
      .all();
    const gone = db
      .select({ sha256: photoTombstones.sha256 })
      .from(photoTombstones)
      .where(and(eq(photoTombstones.userId, userId), inArray(photoTombstones.sha256, hashes)))
      .all();
    return [...new Set([...assets, ...gone].map((row) => row.sha256))];
  }

  offset(context: PhotoUploadContext, uploadId: string): { offset: number } {
    this.owned(context, uploadId);
    return { offset: this.files.written(uploadId) };
  }

  append(
    context: PhotoUploadContext,
    uploadId: string,
    offset: number,
    bytes: ArrayBuffer,
  ): Promise<{ offset: number }> {
    return this.files.exclusive(uploadId, async () => {
      const upload = this.owned(context, uploadId);
      this.storage.ensureReady();
      const current = this.files.written(uploadId);
      if (offset !== current) throw new ConflictError("photos.wrongOffset", { offset: current });
      const data = new Uint8Array(bytes);
      if (data.byteLength > PHOTO_CHUNK_BYTES || current + data.byteLength > upload.size) {
        throw new ValidationError("photos.chunkTooLarge");
      }
      await this.files.write(uploadId, current, data);
      return { offset: current + data.byteLength };
    });
  }

  finish(context: PhotoUploadContext, uploadId: string): Promise<PhotoUploadDone> {
    return this.files.exclusive(uploadId, async () => {
      const upload = this.owned(context, uploadId);
      this.storage.ensureReady();
      const written = this.files.written(uploadId);
      if (written !== upload.size) throw new ConflictError("photos.uploadIncomplete", { offset: written });
      const sha256 = await this.files.sha256(uploadId, upload.size);
      if (upload.sha256 && upload.sha256 !== sha256) {
        await this.discard(uploadId);
        throw new ConflictError("photos.hashMismatch");
      }
      const known = this.known(upload, upload.source, sha256);
      if (known && !(known.status === "deleted" && upload.sha256)) {
        await this.discard(uploadId);
        return { status: "duplicate", assetId: known.status === "duplicate" ? known.assetId : "" };
      }
      await this.files.flush(uploadId);
      return { status: "created", assetId: this.store(upload, sha256) };
    });
  }

  cancel(context: PhotoUploadContext, uploadId: string): Promise<{ success: true }> {
    return this.files.exclusive(uploadId, async () => {
      this.owned(context, uploadId);
      await this.discard(uploadId);
      return { success: true as const };
    });
  }

  async removeStale(now = new Date()): Promise<number> {
    const before = new Date(now.getTime() - STALE_MS).toISOString();
    const stale = db.select({ id: photoUploads.id }).from(photoUploads).where(lt(photoUploads.createdAt, before)).all();
    if (stale.length > 0) this.storage.ensureReady();
    for (const { id } of stale) await this.files.exclusive(id, () => this.discard(id));
    return stale.length;
  }

  private known(
    context: { userId: number; shareId?: string | null; eventId?: string | null },
    source: PhotoSource,
    sha256: string,
  ): PhotoUploadStart | null {
    const existing = db
      .select()
      .from(photoAssets)
      .where(and(eq(photoAssets.userId, context.userId), eq(photoAssets.sha256, sha256)))
      .get();
    if (existing) {
      if (source === "guest") {
        const inEvent = !existing.deletedAt && !existing.hiddenByLive && existing.eventId === context.eventId;
        return { status: "duplicate", assetId: inEvent ? existing.id : crypto.randomUUID() };
      }
      if (source === "web") {
        if (existing.deletedAt) this.restore(existing);
        if (context.eventId) this.addToEvent(existing, context.eventId);
      }
      return { status: "duplicate", assetId: existing.id };
    }
    if (source !== "android") return null;
    const gone = db.select().from(photoTombstones).where(tombstoned(context.userId, sha256)).get();
    return gone ? { status: "deleted" } : null;
  }

  private addToEvent(asset: PhotoAssetRow, eventId: string): void {
    if (asset.eventId === eventId) return;
    const rows = withLivePartners([asset]);
    for (const row of rows) {
      db.update(photoAssets).set({ eventId, eventByUser: true }).where(eq(photoAssets.id, row.id)).run();
    }
    refreshEvents([asset.eventId, eventId]);
  }

  private restore(asset: PhotoAssetRow): void {
    const rows = withLivePartners([asset]);
    for (const row of rows) {
      db.update(photoAssets).set({ deletedAt: null }).where(eq(photoAssets.id, row.id)).run();
    }
    refreshEvents(rows.map((row) => row.eventId));
  }

  private store(upload: UploadRow, sha256: string): string {
    const id = crypto.randomUUID();
    const ext = photoExtension(upload.name);
    const fromName = takenAtFromName(upload.name);
    const modified = upload.modifiedAt ? new Date(upload.modifiedAt) : null;
    const fromFile = modified && !Number.isNaN(modified.getTime()) ? localDateTime(modified) : null;
    const event = upload.eventId ? this.findEvent(upload.userId, upload.eventId) : undefined;
    const uploaded = fromFile ?? localDateTime(new Date());
    const takenAt = fromName ?? (event && upload.source === "guest" ? within(uploaded, event) : uploaded);
    const path = this.storage.relativePath(upload.userId, takenAt, id, ext);
    const target = this.storage.originalPath({ path });
    this.storage.prepareParent(target);
    const source = this.storage.uploadPath(upload.id);
    renameSync(source, target);
    const eventId = event?.id ?? null;
    try {
      db.transaction(() => {
        db.insert(photoAssets)
          .values({
            id,
            userId: upload.userId,
            sha256,
            size: upload.size,
            kind: photoKindOf(upload.name) ?? "image",
            ext,
            originalName: upload.name,
            path,
            source: upload.source,
            folder: upload.folder,
            takenAt,
            takenSource: fromName ? "filename" : "file",
            eventId,
            eventByUser: eventId !== null,
            guestName: upload.guestName,
            shareId: upload.shareId,
            createdAt: nowIso(),
          })
          .run();
        db.delete(photoTombstones).where(tombstoned(upload.userId, sha256)).run();
        db.delete(photoUploads).where(eq(photoUploads.id, upload.id)).run();
        this.jobs.enqueue(id, "derive", upload.source === "android" ? 0 : INTERACTIVE_PRIORITY);
      });
    } catch (error) {
      renameSync(target, source);
      throw error;
    }
    refreshEvents([eventId]);
    return id;
  }

  private resumable(context: PhotoUploadContext, name: string, input: PhotoUploadInput): UploadRow | undefined {
    const same = (column: AnyColumn, value: string | null | undefined) => (value ? eq(column, value) : isNull(column));
    return db
      .select()
      .from(photoUploads)
      .where(
        and(
          eq(photoUploads.userId, context.userId),
          eq(photoUploads.name, name),
          eq(photoUploads.size, input.size),
          eq(photoUploads.source, context.source),
          same(photoUploads.sha256, input.sha256),
          input.sha256 ? undefined : same(photoUploads.modifiedAt, input.modifiedAt),
          same(photoUploads.shareId, context.shareId),
          same(photoUploads.guestName, context.guestName),
          same(photoUploads.eventId, context.eventId),
        ),
      )
      .get();
  }

  private owned(context: PhotoUploadContext, uploadId: string): UploadRow {
    const row = db
      .select()
      .from(photoUploads)
      .where(and(eq(photoUploads.id, uploadId), eq(photoUploads.userId, context.userId)))
      .get();
    const sameShare = row && row.shareId === (context.shareId ?? null);
    return orNotFound(sameShare ? row : null, "photos.uploadNotFound");
  }

  private findEvent(userId: number, eventId: string) {
    return db
      .select({ id: photoEvents.id, startAt: photoEvents.startAt, endAt: photoEvents.endAt })
      .from(photoEvents)
      .where(and(eq(photoEvents.id, eventId), eq(photoEvents.userId, userId)))
      .get();
  }

  private ownedEvent(userId: number, eventId: string): void {
    orNotFound(this.findEvent(userId, eventId), "photos.eventNotFound");
  }

  private async discard(uploadId: string): Promise<void> {
    await this.files.remove(uploadId);
    db.delete(photoUploads).where(eq(photoUploads.id, uploadId)).run();
  }
}
