import { existsSync } from "node:fs";
import { and, count, eq, gt, sql, sum } from "drizzle-orm";
import db from "../../db/client";
import { users } from "../../db/schema";
import { photoAssets, photoEvents, photoUploads } from "../../db/schema/photos";
import { PHOTO_PAGE_MAX, type PhotoVariant } from "../../shared/photos";
import type { PhotoAsset, PhotoAssetRow, PhotoGuestEvent, PhotoPage, PhotoUploadStart } from "../../types/photos";
import { AppError, ForbiddenError, NotFoundError, orNotFound, ValidationError } from "../../utils/errors";
import type { PhotosAssets } from "./photos-assets";
import { decodeCursor, encodeCursor, toAssets, visibleAssets } from "./photos-records";
import type { PhotosShares, ShareRow } from "./photos-shares";
import type { PhotosUploads, PhotoUploadContext } from "./photos-uploads";

export const GUEST_DAILY_FILES = 500;
export const GUEST_DAILY_BYTES = 20 * 1024 * 1024 * 1024;
export const GUEST_PAGE = 100;
export const GUEST_NAME_MAX = 60;

export interface GuestUploadInput {
  guestName: string;
  name: string;
  size: number;
  sha256?: string;
}

const anonymous = (asset: PhotoAsset): PhotoAsset => ({
  ...asset,
  name: "",
  place: null,
  favorite: false,
  deletedAt: null,
});

export class PhotosGuest {
  constructor(
    private readonly shares: PhotosShares,
    private readonly assets: PhotosAssets,
    private readonly uploads: PhotosUploads,
  ) {}

  event(token: string): PhotoGuestEvent {
    const share = this.shares.resolve(token);
    const event = orNotFound(
      db.select().from(photoEvents).where(eq(photoEvents.id, share.eventId)).get(),
      "photos.shareNotFound",
    );
    const owner = db.select({ name: users.username }).from(users).where(eq(users.userId, share.userId)).get();
    const members = this.members(share);
    const total = db.select({ n: count() }).from(photoAssets).where(members).get()?.n ?? 0;
    const cover =
      (event.coverId
        ? db
            .select()
            .from(photoAssets)
            .where(and(members, eq(photoAssets.id, event.coverId)))
            .get()
        : undefined) ?? db.select().from(photoAssets).where(members).orderBy(photoAssets.takenAt).limit(1).get();
    return {
      title: event.title,
      startAt: event.startAt,
      endAt: event.endAt,
      owner: owner?.name ?? "",
      count: total,
      cover: cover ? anonymous(toAssets([cover])[0]) : null,
      allowUpload: share.allowUpload,
      allowDownload: share.allowDownload,
    };
  }

  page(token: string, cursor?: string, limit = GUEST_PAGE): PhotoPage {
    const share = this.shares.resolve(token);
    const members = this.members(share);
    const after = cursor ? decodeCursor(cursor) : null;
    const size = Math.min(limit, PHOTO_PAGE_MAX);
    const rows = db
      .select()
      .from(photoAssets)
      .where(
        and(
          members,
          after ? sql`(${photoAssets.takenAt}, ${photoAssets.id}) > (${after.takenAt}, ${after.id})` : undefined,
        ),
      )
      .orderBy(photoAssets.takenAt, photoAssets.id)
      .limit(size + 1)
      .all();
    const page = rows.slice(0, size);
    const last = page.at(-1);
    return {
      assets: toAssets(page).map(anonymous),
      next: rows.length > size && last ? encodeCursor(last.takenAt, last.id) : null,
      total: db.select({ n: count() }).from(photoAssets).where(members).get()?.n ?? 0,
    };
  }

  file(token: string, id: string, variant: PhotoVariant, request: Request, download: boolean) {
    const share = this.shares.resolve(token);
    const asset = orNotFound(
      db
        .select()
        .from(photoAssets)
        .where(and(this.members(share), eq(photoAssets.id, id)))
        .get(),
      "photos.assetNotFound",
    );
    if ((download || variant === "original") && !share.allowDownload) {
      throw new ForbiddenError("photos.downloadNotAllowed");
    }
    const bare = this.withoutLocation(asset);
    if (variant === "live" && !bare && asset.liveVideoId && !this.hasLiveTwin(asset.liveVideoId)) {
      throw new NotFoundError("photos.fileNotFound");
    }
    const served = (download || variant === "original") && !bare;
    const substitute = asset.kind === "video" ? "video" : "screen";
    const safeVariant = served && (variant === "original" || variant === "thumb") ? substitute : variant;
    const safeAsset = { ...asset, originalName: `photo-${asset.id.slice(0, 8)}.${asset.ext}` };
    return this.assets.fileResponse(safeAsset, safeVariant, request, download);
  }

  startUpload(token: string, input: GuestUploadInput): PhotoUploadStart {
    const share = this.uploadShare(token);
    const guestName = input.guestName.trim();
    if (!guestName || guestName.length > GUEST_NAME_MAX) throw new ValidationError("photos.guestNameRequired");
    this.checkQuota(share, input);
    const { name, size, sha256 } = input;
    return this.uploads.start({ ...this.context(share), guestName, eventId: share.eventId }, { name, size, sha256 });
  }

  append(token: string, uploadId: string, offset: number, bytes: ArrayBuffer) {
    return this.uploads.append(this.context(this.uploadShare(token)), uploadId, offset, bytes);
  }

  finish(token: string, uploadId: string) {
    return this.uploads.finish(this.context(this.uploadShare(token)), uploadId);
  }

  private context(share: ShareRow): PhotoUploadContext {
    return { userId: share.userId, source: "guest", shareId: share.id };
  }

  private uploadShare(token: string): ShareRow {
    const share = this.shares.resolve(token);
    if (!share.allowUpload) throw new ForbiddenError("photos.uploadNotAllowed");
    return share;
  }

  private members(share: ShareRow) {
    return and(visibleAssets(share.userId), eq(photoAssets.eventId, share.eventId));
  }

  private hasLiveTwin(liveVideoId: string): boolean {
    const partner = db.select().from(photoAssets).where(eq(photoAssets.id, liveVideoId)).get();
    return !!partner && existsSync(this.assets.storage.variantPath(partner, "video"));
  }

  private withoutLocation(asset: PhotoAssetRow): boolean {
    if (asset.status !== "ready" || asset.lat !== null || asset.lon !== null) return false;
    if (!asset.liveVideoId) return true;
    const partner = db
      .select({ lat: photoAssets.lat, lon: photoAssets.lon })
      .from(photoAssets)
      .where(eq(photoAssets.id, asset.liveVideoId))
      .get();
    return !partner || (partner.lat === null && partner.lon === null);
  }

  private checkQuota(share: ShareRow, input: GuestUploadInput): void {
    const since = new Date(Date.now() - 86_400_000).toISOString();
    const done = db
      .select({ files: count(), bytes: sum(photoAssets.size) })
      .from(photoAssets)
      .where(and(eq(photoAssets.shareId, share.id), gt(photoAssets.createdAt, since)))
      .get();
    const pending = db
      .select({ name: photoUploads.name, size: photoUploads.size })
      .from(photoUploads)
      .where(and(eq(photoUploads.shareId, share.id), gt(photoUploads.createdAt, since)))
      .all()
      .filter((upload) => upload.name !== input.name || upload.size !== input.size);
    const files = (done?.files ?? 0) + pending.length + 1;
    const bytes = Number(done?.bytes ?? 0) + pending.reduce((total, upload) => total + upload.size, 0) + input.size;
    if (files > GUEST_DAILY_FILES || bytes > GUEST_DAILY_BYTES) {
      throw new AppError(429, "photos.shareLimitReached", {}, { "Retry-After": "3600" });
    }
  }
}
