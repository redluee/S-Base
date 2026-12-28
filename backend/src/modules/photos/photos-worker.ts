import { mkdirSync } from "node:fs";
import { and, count, eq, isNull, ne, sum } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoFaces } from "../../db/schema";
import type { PhotoJobType } from "../../shared/photos";
import type {
  PhotoAssetRow,
  PhotoDeriveResult,
  PhotoEmbedResult,
  PhotoFacesResult,
  PhotoStatus,
  PhotoWorkerJob,
} from "../../types/photos";
import { ValidationError } from "../../utils/errors";
import type { PhotosJobs, PhotoJobRow } from "./photos-jobs";
import { refreshEvents, visibleAssets } from "./photos-records";
import type { PhotosStorage } from "./photos-storage";

export interface PhotosWorkerHooks {
  derived: (assetId: string) => void;
  faces: (assetId: string, faces: PhotoFacesResult["faces"]) => void;
  embedded: (assetId: string, embedding: string) => void;
}

const LIVE_IMAGE_EXTENSIONS = ["heic", "heif", "jpg", "jpeg"];
const SUCCESS = { success: true } as const;

const assetOf = (id: string) => db.select().from(photoAssets).where(eq(photoAssets.id, id)).get();

export class PhotosWorker {
  constructor(
    readonly storage: PhotosStorage,
    readonly jobs: PhotosJobs,
    readonly hooks: PhotosWorkerHooks,
  ) {}

  claim(types: PhotoJobType[], limit: number): { jobs: PhotoWorkerJob[] } {
    this.storage.ensureReady();
    this.jobs.seen();
    const jobs = this.jobs.claim(types, limit).map(({ job, asset }) => {
      const outputDir = this.storage.derivedDir(asset.id);
      mkdirSync(outputDir, { recursive: true });
      return {
        id: job.id,
        type: job.type,
        assetId: asset.id,
        kind: asset.kind,
        ext: asset.ext,
        originalName: asset.originalName,
        sourcePath: this.storage.originalPath(asset),
        outputDir,
      };
    });
    return { jobs };
  }

  derive(jobId: string, result: PhotoDeriveResult) {
    return this.apply(jobId, "derive", (job, asset) => {
      const useTakenAt = result.takenAt !== null && asset.takenSource !== "manual";
      db.update(photoAssets)
        .set({
          status: "ready",
          width: result.width,
          height: result.height,
          durationMs: result.durationMs,
          ...(useTakenAt ? { takenAt: result.takenAt as string, takenSource: "exif" as const } : {}),
          lat: result.lat ?? asset.lat,
          lon: result.lon ?? asset.lon,
          camera: result.camera,
          contentId: result.contentId,
          tint: result.tint,
          colors: result.colors,
          hasLive: result.hasLive || asset.liveVideoId !== null,
        })
        .where(eq(photoAssets.id, asset.id))
        .run();
      this.pair(asset.userId, asset.id);
      const current = assetOf(asset.id) as PhotoAssetRow;
      refreshEvents([current.eventId]);
      this.hooks.derived(asset.id);
      if (current.hiddenByLive) return;
      this.jobs.enqueue(asset.id, "faces", job.priority);
      this.jobs.enqueue(asset.id, "embed", job.priority);
    });
  }

  faces(jobId: string, result: PhotoFacesResult) {
    return this.apply(jobId, "faces", (_job, asset) => this.hooks.faces(asset.id, result.faces));
  }

  embed(jobId: string, result: PhotoEmbedResult) {
    return this.apply(jobId, "embed", (_job, asset) => {
      db.update(photoAssets).set({ labels: result.labels }).where(eq(photoAssets.id, asset.id)).run();
      this.hooks.embedded(asset.id, result.embedding);
    });
  }

  fail(jobId: string, error: string, permanent: boolean) {
    this.jobs.seen();
    const job = this.jobs.find(jobId);
    if (job && job.status !== "done") this.jobs.fail(job, error, permanent);
    return SUCCESS;
  }

  status(userId: number): PhotoStatus {
    const visible = db.select({ value: count() }).from(photoAssets).where(visibleAssets(userId)).get();
    const stored = db
      .select({ value: sum(photoAssets.size) })
      .from(photoAssets)
      .where(eq(photoAssets.userId, userId))
      .get();
    return {
      assets: visible?.value ?? 0,
      bytes: Number(stored?.value ?? 0),
      freeBytes: this.storage.freeBytes(),
      jobs: this.jobs.counts(userId),
      workerSeenAt: this.jobs.workerSeenAt,
    };
  }

  private apply(jobId: string, type: PhotoJobType, write: (job: PhotoJobRow, asset: PhotoAssetRow) => void) {
    this.jobs.seen();
    const job = this.jobs.find(jobId);
    if (!job) return SUCCESS;
    if (job.type !== type) throw new ValidationError("photos.wrongJobType");
    const asset = assetOf(job.assetId);
    if (!asset || job.status === "done") return SUCCESS;
    this.storage.ensureReady();
    write(job, asset);
    this.jobs.complete(job.id);
    return SUCCESS;
  }

  private pair(userId: number, assetId: string): void {
    const asset = assetOf(assetId);
    if (!asset?.contentId || asset.liveVideoId || asset.hiddenByLive) return;
    const isImage = LIVE_IMAGE_EXTENSIONS.includes(asset.ext);
    if (!isImage && asset.ext !== "mov") return;
    const partner = db
      .select()
      .from(photoAssets)
      .where(
        and(
          eq(photoAssets.userId, userId),
          eq(photoAssets.contentId, asset.contentId),
          ne(photoAssets.id, asset.id),
          eq(photoAssets.hiddenByLive, false),
          isNull(photoAssets.liveVideoId),
        ),
      )
      .all()
      .find((other) => (isImage ? other.ext === "mov" : LIVE_IMAGE_EXTENSIONS.includes(other.ext)));
    if (!partner) return;
    const [image, video] = isImage ? [asset, partner] : [partner, asset];
    db.update(photoAssets).set({ liveVideoId: video.id, hasLive: true }).where(eq(photoAssets.id, image.id)).run();
    db.update(photoAssets)
      .set({ hiddenByLive: true, deletedAt: image.deletedAt, eventId: image.eventId })
      .where(eq(photoAssets.id, video.id))
      .run();
    this.jobs.drop(video.id, ["faces", "embed"]);
    db.delete(photoFaces).where(eq(photoFaces.assetId, video.id)).run();
    refreshEvents([video.eventId, image.eventId]);
  }
}
