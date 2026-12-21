import type { Attachment, NotesItem, NotesItemOf } from "@backend/shared/notes";
import type { NotesFileResult } from "@backend/types/notes";
import { ApiError } from "@/lib/api/core";
import { attachmentKindFromMime } from "../attachment-helpers";
import { backoffDelay } from "./notes-items";

export interface PendingUploadMeta {
  id: string;
  entryId: string;
  name: string;
  mime: string;
  createdAt: number;
  failed?: string;
}

export interface PendingUpload extends PendingUploadMeta {
  blob: Blob;
  attempts: number;
  nextAttempt: number;
  attachment?: Attachment;
}

export type UploadDecision = "upload" | "attach" | "wait" | "drop";

export function newPendingUpload(
  entryId: string,
  file: { name: string; type: string },
  blob: Blob,
  id: string,
  time: number,
): PendingUpload {
  return { id, entryId, name: file.name, mime: file.type, blob, createdAt: time, attempts: 0, nextAttempt: 0 };
}

export function isPendingUpload(value: unknown): value is PendingUpload {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.id === "string" &&
    typeof v.entryId === "string" &&
    typeof v.name === "string" &&
    typeof v.mime === "string" &&
    typeof v.blob === "object" &&
    v.blob !== null
  );
}

export function uploadDecision(upload: PendingUpload, entry: NotesItem | undefined, now: number): UploadDecision {
  if (!entry) return "wait";
  if (entry.type !== "entry") return "drop";
  if (upload.failed || now < upload.nextAttempt) return "wait";
  if (upload.attachment) return "attach";
  return entry.deletedAt === null ? "upload" : "wait";
}

export function retryLater(upload: PendingUpload, now: number): PendingUpload {
  const attempts = upload.attempts + 1;
  return { ...upload, attempts, nextAttempt: now + backoffDelay(attempts) };
}

export function isNetworkFailure(error: unknown): boolean {
  return !(error instanceof ApiError);
}

export function isRetryableUploadError(error: unknown): boolean {
  if (!(error instanceof ApiError)) return true;
  return error.status >= 500 || [401, 403, 429].includes(error.status);
}

export function afterUploadFailure(upload: PendingUpload, error: unknown, now: number): PendingUpload {
  if (isRetryableUploadError(error)) return retryLater(upload, now);
  return { ...upload, failed: error instanceof ApiError ? error.key : "notes.capture.attachFailed" };
}

export function attachmentFromUpload(result: NotesFileResult, file: { name: string; type: string }): Attachment {
  const mime = result.mime ?? (file.type || undefined);
  const name = result.name ?? file.name;
  return { kind: attachmentKindFromMime(mime, name), url: result.url, hash: result.hash, size: result.size, name, mime };
}

export function appendAttachment(list: readonly Attachment[], attachment: Attachment): Attachment[] {
  const same = (a: Attachment) => a.url === attachment.url || (!!attachment.hash && a.hash === attachment.hash);
  return list.some(same) ? [...list] : [...list, attachment];
}

export function asEntry(item: NotesItem | undefined): NotesItemOf<"entry"> | undefined {
  return item?.type === "entry" ? (item as NotesItemOf<"entry">) : undefined;
}

export function pendingByEntry(uploads: Iterable<PendingUploadMeta>): Map<string, PendingUploadMeta[]> {
  const map = new Map<string, PendingUploadMeta[]>();
  for (const { id, entryId, name, mime, createdAt, failed } of uploads) {
    const meta: PendingUploadMeta = { id, entryId, name, mime, createdAt, ...(failed ? { failed } : {}) };
    map.set(entryId, [...(map.get(entryId) ?? []), meta]);
  }
  for (const list of map.values()) list.sort((a, b) => a.createdAt - b.createdAt);
  return map;
}
