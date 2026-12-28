import { PhotosAssets } from "./photos-assets";
import { PhotosBrowse } from "./photos-browse";
import { PhotosDevices } from "./photos-devices";
import { PhotosEvents } from "./photos-events";
import { PhotosFaces } from "./photos-faces";
import { PhotosFlashbacks } from "./photos-flashbacks";
import { PhotosIndex } from "./photos-index";
import { PhotosJobs } from "./photos-jobs";
import { PhotosPeople } from "./photos-people";
import { PhotosPlaces } from "./photos-places";
import { PhotosSearch } from "./photos-search";
import { PhotosShares } from "./photos-shares";
import { PhotosStorage } from "./photos-storage";
import { PhotosTimeline } from "./photos-timeline";
import { PhotosTrash } from "./photos-trash";
import { PhotosUploads } from "./photos-uploads";
import { PhotosWorker } from "./photos-worker";

export class PhotosService {
  readonly storage = new PhotosStorage();
  readonly index = new PhotosIndex();
  readonly jobs = new PhotosJobs();
  readonly devices = new PhotosDevices();
  readonly places = new PhotosPlaces();
  readonly events = new PhotosEvents();
  readonly browse = new PhotosBrowse();
  readonly timeline = new PhotosTimeline(this.events);
  readonly flashbacks = new PhotosFlashbacks();
  readonly faces = new PhotosFaces(this.index, this.storage);
  readonly people = new PhotosPeople(this.faces);
  readonly search = new PhotosSearch(this.index);
  readonly shares = new PhotosShares();
  readonly assets = new PhotosAssets(this.storage, (assetId) => this.events.schedule(assetId));
  readonly trash = new PhotosTrash(this.storage, this.index);
  readonly uploads = new PhotosUploads(this.storage, this.jobs);
  readonly worker = new PhotosWorker(this.storage, this.jobs, {
    derived: (assetId) => {
      this.places.locate(assetId);
      this.events.schedule(assetId);
    },
    faces: (assetId, faces) => this.faces.store(assetId, faces),
    embedded: (assetId, embedding) => this.index.putImage(assetId, embedding),
  });
}
