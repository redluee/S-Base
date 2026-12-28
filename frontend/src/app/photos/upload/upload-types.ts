import type { PhotoUploadDone, PhotoUploadStart } from "@backend/types/photos";

export interface UploadSource {
  name: string;
  size: number;
  lastModified: number;
  slice: (start: number, end: number) => Blob;
  arrayBuffer: () => Promise<ArrayBuffer>;
}

export interface UploadInput {
  file: UploadSource;
  folder?: string;
}

export interface UploadStartBody {
  name: string;
  size: number;
  sha256?: string;
  modifiedAt?: string;
  folder?: string;
  eventId?: string;
}

export interface UploadTransport {
  start: (body: UploadStartBody) => Promise<PhotoUploadStart>;
  chunk: (id: string, offset: number, chunk: Blob, signal: AbortSignal) => Promise<{ offset: number }>;
  finish: (id: string) => Promise<PhotoUploadDone>;
  cancel?: (id: string) => Promise<unknown>;
}

export type UploadState =
  | "queued"
  | "hashing"
  | "uploading"
  | "waiting"
  | "done"
  | "duplicate"
  | "deleted"
  | "unsupported"
  | "error";

export interface UploadItem {
  key: string;
  name: string;
  size: number;
  state: UploadState;
  sent: number;
  error?: string;
}

export interface UploadSnapshot {
  items: UploadItem[];
  online: boolean;
  /** Files still queued or in progress. */
  pending: number;
  done: number;
  duplicates: number;
  failed: number;
  sentBytes: number;
  totalBytes: number;
}
