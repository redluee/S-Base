import type { PhotosStorage } from "./photos-storage";

export class PhotosAssets {
  constructor(readonly storage: PhotosStorage) {}
}
