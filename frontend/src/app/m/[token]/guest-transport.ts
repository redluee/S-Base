import type { UploadTransport } from "@/app/photos/upload/upload-types";
import type { PhotosApi } from "@/lib/api/photos";

/** The shared upload engine pointed at a share link; every file carries the guest's name. */
export function guestTransport(api: PhotosApi, token: string, guestName: () => string): UploadTransport {
  return {
    start: ({ name, size, sha256 }) => api.startGuestUpload(token, { guestName: guestName().trim(), name, size, sha256 }),
    chunk: (id, offset, chunk, signal) => api.uploadGuestChunk(token, id, offset, chunk, signal),
    finish: (id) => api.finishGuestUpload(token, id),
  };
}
