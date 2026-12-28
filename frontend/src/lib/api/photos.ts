import { type Fetcher, request as clientRequest } from "./core";
import type { PhotoVariant } from "@backend/shared/photos";
import type {
  PhotoDetail,
  PhotoDevice,
  PhotoEvent,
  PhotoFaceReview,
  PhotoFlashback,
  PhotoGuestEvent,
  PhotoMapPlace,
  PhotoMonth,
  PhotoPage,
  PhotoPerson,
  PhotoPlace,
  PhotoSearchResult,
  PhotoShare,
  PhotoStatus,
  PhotoTimeline,
  PhotoUploadDone,
  PhotoUploadStart,
  PhotoYear,
} from "@backend/types/photos";

type Success = { success: true };
type Query = Record<string, string | number | boolean | null | undefined>;

export type PhotoBulk =
  | { action: "favorite" | "unfavorite" | "trash" | "restore" | "purge" }
  | { action: "moveToEvent"; eventId: string | null }
  | { action: "setPlace"; placeId: string | null };

export interface PhotoAssetQuery extends Query {
  cursor?: string | null;
  limit?: number;
  eventId?: string;
  placeId?: string;
  personId?: string;
  favorite?: boolean;
  month?: string;
  everydayStart?: string;
  everydayEnd?: string;
  noPlace?: boolean;
}

export interface PhotoUploadBody {
  name: string;
  size: number;
  sha256?: string;
  modifiedAt?: string;
  folder?: string;
  eventId?: string;
}

const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

function query(params: Query): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== "") search.set(key, String(value));
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

const chunkInit = (chunk: Blob, signal?: AbortSignal): RequestInit => ({
  method: "PUT",
  body: chunk,
  signal,
  headers: { "Content-Type": "application/octet-stream" },
});

export const photoFileUrl = (id: string, variant: PhotoVariant, download = false) =>
  `/api/photos/assets/${id}/file/${variant}${download ? "?download=1" : ""}`;
export const photoFaceUrl = (faceId: string) => `/api/photos/faces/${faceId}/image`;
export const guestFileUrl = (token: string, id: string, variant: PhotoVariant, download = false) =>
  `/api/photos-guest/${token}/assets/${id}/file/${variant}${download ? "?download=1" : ""}`;

export const createPhotosApi = (request: Fetcher) => ({
  assets: (params: PhotoAssetQuery = {}) => request<PhotoPage>(`/photos/assets${query(params)}`),
  asset: (id: string) => request<PhotoDetail>(`/photos/assets/${id}`),
  updateAsset: (id: string, body: { takenAt?: string; favorite?: boolean }) =>
    request<PhotoDetail>(`/photos/assets/${id}`, json("PATCH", body)),
  bulk: (ids: string[], body: PhotoBulk) =>
    request<{ count: number }>("/photos/assets/bulk", json("POST", { ids, ...body })),
  months: () => request<PhotoMonth[]>("/photos/months"),
  years: () => request<PhotoYear[]>("/photos/years"),
  trash: (cursor?: string | null) => request<PhotoPage>(`/photos/trash${query({ cursor })}`),
  emptyTrash: () => request<{ count: number }>("/photos/trash", json("DELETE")),
  status: () => request<PhotoStatus>("/photos/status"),
  retryJobs: () => request<{ count: number }>("/photos/jobs/retry", json("POST")),

  checkUploads: (hashes: string[]) => request<{ known: string[] }>("/photos/uploads/check", json("POST", { hashes })),
  startUpload: (body: PhotoUploadBody) => request<PhotoUploadStart>("/photos/uploads", json("POST", body)),
  uploadChunk: (id: string, offset: number, chunk: Blob, signal?: AbortSignal) =>
    request<{ offset: number }>(`/photos/uploads/${id}?offset=${offset}`, chunkInit(chunk, signal)),
  finishUpload: (id: string) => request<PhotoUploadDone>(`/photos/uploads/${id}/finish`, json("POST")),
  cancelUpload: (id: string) => request<Success>(`/photos/uploads/${id}`, json("DELETE")),

  createPairing: () => request<{ code: string; expiresAt: string }>("/photos/devices/pairing", json("POST")),
  devices: () => request<PhotoDevice[]>("/photos/devices"),
  removeDevice: (id: string) => request<Success>(`/photos/devices/${id}`, json("DELETE")),

  timeline: (cursor?: string | null) => request<PhotoTimeline>(`/photos/timeline${query({ cursor })}`),
  event: (id: string) => request<PhotoEvent>(`/photos/events/${id}`),
  createEvent: (title: string, assetIds: string[]) =>
    request<PhotoEvent>("/photos/events", json("POST", { title, assetIds })),
  updateEvent: (id: string, body: { title?: string; coverId?: string; status?: PhotoEvent["status"] }) =>
    request<PhotoEvent>(`/photos/events/${id}`, json("PATCH", body)),
  removeEvent: (id: string) => request<Success>(`/photos/events/${id}`, json("DELETE")),
  mergeEvents: (id: string, otherId: string) =>
    request<PhotoEvent[]>(`/photos/events/${id}/merge`, json("POST", { otherId })),
  splitEvent: (id: string, at: string) => request<PhotoEvent[]>(`/photos/events/${id}/split`, json("POST", { at })),
  flashbacks: (date: string) => request<PhotoFlashback[]>(`/photos/flashbacks${query({ date })}`),

  places: () => request<PhotoMapPlace[]>("/photos/places"),
  searchPlaces: (q: string) => request<PhotoPlace[]>(`/photos/places/search${query({ q })}`),
  createPlace: (body: { name: string; country?: string; lat?: number; lon?: number; custom: boolean }) =>
    request<PhotoPlace & { id: string }>("/photos/places", json("POST", body)),
  updatePlace: (id: string, body: { name?: string; lat?: number | null; lon?: number | null }) =>
    request<PhotoPlace>(`/photos/places/${id}`, json("PATCH", body)),
  removePlace: (id: string) => request<Success>(`/photos/places/${id}`, json("DELETE")),

  people: (hidden = false) => request<PhotoPerson[]>(`/photos/people${query({ hidden: hidden || undefined })}`),
  updatePerson: (id: string, body: { name?: string | null; hidden?: boolean; coverFaceId?: string }) =>
    request<PhotoPerson>(`/photos/people/${id}`, json("PATCH", body)),
  mergePeople: (id: string, otherId: string) =>
    request<PhotoPerson>(`/photos/people/${id}/merge`, json("POST", { otherId })),
  faceReview: (skip: string[]) => request<PhotoFaceReview | null>(`/photos/people/review${query({ skip: skip.join(",") })}`),
  answerFace: (faceId: string, personId: string, same: boolean) =>
    request<Success>(`/photos/faces/${faceId}/answer`, json("POST", { personId, same })),
  setFacePerson: (faceId: string, body: { personId: string | null } | { name: string }) =>
    request<Success>(`/photos/faces/${faceId}/person`, json("PUT", body)),

  search: (q: string) => request<PhotoSearchResult>(`/photos/search${query({ q })}`),

  share: (eventId: string) => request<PhotoShare | null>(`/photos/events/${eventId}/share`),
  saveShare: (eventId: string, body: { allowUpload: boolean; allowDownload: boolean; expires: boolean }) =>
    request<PhotoShare>(`/photos/events/${eventId}/share`, json("PUT", body)),
  revokeShare: (eventId: string) => request<Success>(`/photos/events/${eventId}/share`, json("DELETE")),
  renewShare: (eventId: string) => request<PhotoShare>(`/photos/events/${eventId}/share/renew`, json("POST")),

  guestEvent: (token: string) => request<PhotoGuestEvent>(`/photos-guest/${token}`),
  guestAssets: (token: string, cursor?: string | null) =>
    request<PhotoPage>(`/photos-guest/${token}/assets${query({ cursor })}`),
  startGuestUpload: (token: string, body: { guestName: string; name: string; size: number; sha256?: string }) =>
    request<PhotoUploadStart>(`/photos-guest/${token}/uploads`, json("POST", body)),
  uploadGuestChunk: (token: string, id: string, offset: number, chunk: Blob, signal?: AbortSignal) =>
    request<{ offset: number }>(`/photos-guest/${token}/uploads/${id}?offset=${offset}`, chunkInit(chunk, signal)),
  finishGuestUpload: (token: string, id: string) =>
    request<PhotoUploadDone>(`/photos-guest/${token}/uploads/${id}/finish`, json("POST")),
});

export type PhotosApi = ReturnType<typeof createPhotosApi>;
export const photosApi = createPhotosApi(clientRequest);
