import type { PhotosIndex } from "./photos-index";
import type { PhotosStorage } from "./photos-storage";
import type { PhotoFacesResult } from "../../types/photos";

export class PhotosFaces {
  constructor(
    readonly index: PhotosIndex,
    readonly storage: PhotosStorage,
  ) {}

  store(_assetId: string, _faces: PhotoFacesResult["faces"]): void {}
}
