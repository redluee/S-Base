import type { PhotosEvents } from "./photos-events";

export class PhotosTimeline {
  constructor(readonly events: PhotosEvents) {}
}
