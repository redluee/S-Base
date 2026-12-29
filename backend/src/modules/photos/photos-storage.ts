import { existsSync, mkdirSync, statfsSync } from "node:fs";
import { rm } from "node:fs/promises";
import { dirname, join } from "node:path";
import { PHOTOS_CACHE_DIR, PHOTOS_DIR, PHOTOS_DIR_IS_DEFAULT } from "../../db/paths";
import type { PhotoVariant } from "../../shared/photos";
import type { PhotoAssetRow } from "../../types/photos";
import { AppError } from "../../utils/errors";

const RESERVE_BYTES = 5 * 1024 * 1024 * 1024;

export class PhotosStorage {
  constructor(
    readonly root = PHOTOS_DIR,
    readonly cache = PHOTOS_CACHE_DIR,
    private readonly createRoot = PHOTOS_DIR_IS_DEFAULT,
  ) {}

  ensureReady(): void {
    if (!existsSync(this.root)) {
      if (!this.createRoot) throw new AppError(503, "photos.storageUnavailable");
      mkdirSync(this.root, { recursive: true });
    }
    mkdirSync(this.cache, { recursive: true });
  }

  ensureSpace(bytes: number): void {
    this.ensureReady();
    const free = this.freeBytes();
    if (free !== null && free - bytes < RESERVE_BYTES) throw new AppError(507, "photos.storageFull");
  }

  freeBytes(): number | null {
    try {
      const stats = statfsSync(this.root);
      return stats.bavail * stats.bsize;
    } catch {
      return null;
    }
  }

  originalPath(asset: Pick<PhotoAssetRow, "path">): string {
    return join(this.root, asset.path);
  }

  relativePath(userId: number, takenAt: string, id: string, ext: string): string {
    return join(String(userId), takenAt.slice(0, 4), takenAt.slice(5, 7), `${takenAt.slice(0, 10)}_${id}.${ext}`);
  }

  uploadPath(uploadId: string): string {
    return join(this.root, ".uploads", uploadId);
  }

  derivedDir(assetId: string): string {
    return join(this.cache, assetId.slice(0, 2), assetId);
  }

  variantPath(asset: Pick<PhotoAssetRow, "id" | "path">, variant: PhotoVariant): string {
    if (variant === "original") return this.originalPath(asset);
    const file = variant === "thumb" || variant === "screen" ? `${variant}.webp` : `${variant}.mp4`;
    return join(this.derivedDir(asset.id), file);
  }

  facePath(assetId: string, faceId: string): string {
    return join(this.derivedDir(assetId), `face_${faceId}.webp`);
  }

  prepareParent(path: string): void {
    mkdirSync(dirname(path), { recursive: true });
  }

  async removeAsset(asset: Pick<PhotoAssetRow, "id" | "path">): Promise<void> {
    await rm(this.originalPath(asset), { force: true });
    await rm(this.derivedDir(asset.id), { recursive: true, force: true });
  }
}
