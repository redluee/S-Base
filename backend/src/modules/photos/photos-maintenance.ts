import type { PhotosService } from "./index";

const INTERVAL_MS = 6 * 60 * 60 * 1000;

export async function runPhotosMaintenance(photos: PhotosService, now = new Date()): Promise<void> {
  try {
    await photos.trash.purgeExpired(now);
    await photos.uploads.removeStale(now);
  } catch (error) {
    console.error("Photo maintenance failed", error);
  }
}

export function startPhotosMaintenance(photos: PhotosService): { stop: () => void } {
  void runPhotosMaintenance(photos);
  const timer = setInterval(() => void runPhotosMaintenance(photos), INTERVAL_MS);
  timer.unref();
  return { stop: () => clearInterval(timer) };
}
