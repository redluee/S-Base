import type { PhotosStorage } from "./photos-storage";
import type { PhotosIndex } from "./photos-index";

export class PhotosTrash {
  constructor(
    readonly storage: PhotosStorage,
    readonly index: PhotosIndex,
  ) {}
}
