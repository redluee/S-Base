import type { PhotosStorage } from "./photos-storage";
import type { PhotosJobs } from "./photos-jobs";
import type { PhotoFacesResult } from "../../types/photos";

export interface PhotosWorkerHooks {
  derived: (assetId: string) => void;
  faces: (assetId: string, faces: PhotoFacesResult["faces"]) => void;
  embedded: (assetId: string, embedding: string) => void;
}

export class PhotosWorker {
  constructor(
    readonly storage: PhotosStorage,
    readonly jobs: PhotosJobs,
    readonly hooks: PhotosWorkerHooks,
  ) {}
}
