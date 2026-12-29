import type { photoAssets } from "../db/schema/photos";
import type {
  PhotoColor,
  PhotoEventStatus,
  PhotoJobStatus,
  PhotoJobType,
  PhotoKind,
  PhotoSource,
} from "../shared/photos";

export type PhotoAssetRow = typeof photoAssets.$inferSelect;

export interface PhotoUploadInput {
  name: string;
  size: number;
  sha256?: string;
  modifiedAt?: string;
  folder?: string;
}

export type PhotoUploadBody = PhotoUploadInput & { eventId?: string };

export interface PhotoAsset {
  id: string;
  kind: PhotoKind;
  status: PhotoAssetRow["status"];
  name: string;
  takenAt: string;
  width: number;
  height: number;
  durationMs: number | null;
  favorite: boolean;
  tint: string | null;
  place: { id: string; name: string } | null;
  eventId: string | null;
  hasLive: boolean;
  guestName: string | null;
  deletedAt: string | null;
}

export interface PhotoPage {
  assets: PhotoAsset[];
  next: string | null;
  total: number;
}

export interface PhotoPersonRef {
  id: string;
  name: string | null;
  faceId: string | null;
}

export interface PhotoFaceBox {
  id: string;
  person: PhotoPersonRef | null;
  confirmed: boolean;
  x: number;
  y: number;
  w: number;
  h: number;
}

export interface PhotoDetail extends PhotoAsset {
  size: number;
  camera: string | null;
  lat: number | null;
  lon: number | null;
  source: PhotoSource;
  folder: string | null;
  colors: PhotoColor[];
  labels: { nl: string; en: string }[];
  faces: PhotoFaceBox[];
  event: { id: string; title: string } | null;
}

export interface PhotoEvent {
  id: string;
  title: string;
  status: PhotoEventStatus;
  startAt: string;
  endAt: string;
  count: number;
  cover: PhotoAsset | null;
  places: string[];
  people: PhotoPersonRef[];
  shared: boolean;
}

export type PhotoChapter =
  | { type: "event"; event: PhotoEvent; preview: PhotoAsset[] }
  | { type: "everyday"; startAt: string; endAt: string; count: number; preview: PhotoAsset[] };

export interface PhotoTimeline {
  chapters: PhotoChapter[];
  next: string | null;
}

export interface PhotoMonth {
  month: string;
  count: number;
}

export interface PhotoYear {
  year: string;
  count: number;
  events: number;
  cover: PhotoAsset | null;
}

export interface PhotoFlashback {
  id: string;
  kind: "day" | "event";
  yearsAgo: number;
  title: string | null;
  date: string;
  assets: PhotoAsset[];
}

export interface PhotoPlace {
  id: string | null;
  name: string;
  country: string | null;
  lat: number | null;
  lon: number | null;
  custom: boolean;
  count: number;
}

export interface PhotoMapPlace extends PhotoPlace {
  id: string;
  cover: PhotoAsset | null;
}

export interface PhotoPerson {
  id: string;
  name: string | null;
  faceId: string | null;
  hidden: boolean;
  count: number;
}

export interface PhotoFaceReview {
  face: { id: string; assetId: string; takenAt: string };
  person: PhotoPerson;
}

export interface PhotoFaceReviews {
  questions: PhotoFaceReview[];
  remaining: number;
}

export interface PhotoShare {
  id: string;
  eventId: string;
  token: string;
  allowUpload: boolean;
  allowDownload: boolean;
  expiresAt: string | null;
  createdAt: string;
}

export interface PhotoGuestEvent {
  title: string;
  startAt: string;
  endAt: string;
  owner: string;
  count: number;
  cover: PhotoAsset | null;
  allowUpload: boolean;
  allowDownload: boolean;
}

export interface PhotoDevice {
  id: string;
  name: string;
  createdAt: string;
  lastSeenAt: string | null;
}

export type PhotoUploadStart =
  | { status: "ready"; uploadId: string; offset: number; chunkBytes: number }
  | { status: "duplicate"; assetId: string }
  | { status: "deleted" };

export type PhotoUploadDone = { status: "created" | "duplicate"; assetId: string };

export interface PhotoStatus {
  assets: number;
  bytes: number;
  freeBytes: number | null;
  jobs: { type: PhotoJobType; status: PhotoJobStatus; count: number }[];
  workerSeenAt: string | null;
}

export interface PhotoWorkerJob {
  id: string;
  type: PhotoJobType;
  assetId: string;
  kind: PhotoKind;
  ext: string;
  originalName: string;
  sourcePath: string;
  outputDir: string;
}

export interface PhotoDeriveResult {
  width: number;
  height: number;
  durationMs: number | null;
  takenAt: string | null;
  lat: number | null;
  lon: number | null;
  camera: string | null;
  contentId: string | null;
  tint: string;
  colors: PhotoColor[];
  hasLive: boolean;
}

export interface PhotoFacesResult {
  faces: { x: number; y: number; w: number; h: number; score: number; quality: number; embedding: string }[];
}

export interface PhotoEmbedResult {
  embedding: string;
  labels: { nl: string; en: string }[];
}

export interface PhotoSearchChip {
  kind: "color" | "person" | "place" | "event" | "kind" | "date" | "content";
  label: string;
}

export interface PhotoSearchResult {
  assets: PhotoAsset[];
  chips: PhotoSearchChip[];
  semantic: boolean;
}
