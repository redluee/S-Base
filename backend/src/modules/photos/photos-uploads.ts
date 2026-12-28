import type { PhotosStorage } from "./photos-storage";
import type { PhotosJobs } from "./photos-jobs";

export class PhotosUploads {
  constructor(
    readonly storage: PhotosStorage,
    readonly jobs: PhotosJobs,
  ) {}
}
