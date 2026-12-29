import type { PhotoAsset } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { showToast } from "./toast";

export function toggleFavorite(
  assets: PhotoAsset[],
  id: string,
  update: (ids: string[], patch: Partial<PhotoAsset>) => void,
): void {
  const asset = assets.find((candidate) => candidate.id === id);
  if (!asset) return;
  const favorite = !asset.favorite;
  update([id], { favorite });
  photosApi.updateAsset(id, { favorite }).catch((error) => {
    update([id], { favorite: !favorite });
    showToast(apiErrorMessage(error, "photos.actionFailed"));
  });
}
