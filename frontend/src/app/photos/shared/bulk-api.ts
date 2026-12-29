import { PHOTO_BULK_MAX } from "@backend/shared/photos";
import type { PhotoBulk } from "@/lib/api/photos";
import { photosApi } from "@/lib/api/photos";

export async function bulkAll(ids: string[], body: PhotoBulk): Promise<void> {
  for (let start = 0; start < ids.length; start += PHOTO_BULK_MAX) {
    await photosApi.bulk(ids.slice(start, start + PHOTO_BULK_MAX), body);
  }
}

export function downloadOriginals(urls: string[]): void {
  urls.forEach((url, index) => {
    setTimeout(() => {
      const link = document.createElement("a");
      link.href = url;
      link.download = "";
      document.body.append(link);
      link.click();
      link.remove();
    }, index * 400);
  });
}
