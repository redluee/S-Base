import { describe, expect, test } from "bun:test";
import type { NotesItem } from "@backend/shared/notes";
import { ApiError } from "@/lib/api/core";
import {
  afterUploadFailure,
  appendAttachment,
  isNetworkFailure,
  isRetryableUploadError,
  isPendingUpload,
  newPendingUpload,
  pendingByEntry,
  uploadDecision,
} from "./pending-uploads";

const blob = new Blob(["x"]);
const upload = newPendingUpload("e1", { name: "a.jpg", type: "image/jpeg" }, blob, "u1", 10);
const item = (type: string, deletedAt: number | null = null) => ({ id: "e1", type, deletedAt }) as NotesItem;

describe("pending uploads", () => {
  test("decides to upload, wait or drop", () => {
    expect(uploadDecision(upload, item("entry"), 10)).toBe("upload");
    expect(uploadDecision({ ...upload, nextAttempt: 50 }, item("entry"), 10)).toBe("wait");
    expect(uploadDecision(upload, undefined, 10)).toBe("drop");
    expect(uploadDecision(upload, item("entry", 5), 10)).toBe("wait");
    expect(uploadDecision(upload, item("task"), 10)).toBe("drop");
    expect(uploadDecision({ ...upload, failed: "upload.tooLarge" }, item("entry"), 10)).toBe("wait");
    expect(uploadDecision({ ...upload, failed: "upload.tooLarge" }, undefined, 10)).toBe("drop");
  });

  test("attaches an uploaded file even to a trashed entry", () => {
    const uploaded = { ...upload, attachment: { kind: "photo" as const, url: "/u/a" } };
    expect(uploadDecision(uploaded, item("entry", 5), 10)).toBe("attach");
    expect(uploadDecision(uploaded, item("entry"), 10)).toBe("attach");
  });

  test("backs off after each retryable failure", () => {
    const once = afterUploadFailure(upload, new TypeError("network"), 100);
    expect(once).toMatchObject({ attempts: 1, nextAttempt: 2100 });
    expect(afterUploadFailure(once, new ApiError("x", 503), 100)).toMatchObject({ attempts: 2, nextAttempt: 4100 });
  });

  test("marks a refused upload as failed without retrying", () => {
    const refused = afterUploadFailure(upload, new ApiError("upload.tooLarge", 400), 100);
    expect(refused).toMatchObject({ failed: "upload.tooLarge", attempts: 0, nextAttempt: 0 });
  });

  test("retries only network failures, 5xx, 429, 401 and 403", () => {
    for (const status of [500, 502, 429, 401, 403]) expect(isRetryableUploadError(new ApiError("x", status))).toBe(true);
    for (const status of [400, 404, 413, 415]) expect(isRetryableUploadError(new ApiError("x", status))).toBe(false);
    expect(isRetryableUploadError(new TypeError("Failed to fetch"))).toBe(true);
  });

  test("tells network failures from server answers", () => {
    expect(isNetworkFailure(new TypeError("Failed to fetch"))).toBe(true);
    expect(isNetworkFailure(new ApiError("upload.tooLarge", 400))).toBe(false);
  });

  test("appends an attachment once", () => {
    const att = { kind: "photo" as const, url: "/u/a", hash: "h" };
    expect(appendAttachment([], att)).toEqual([att]);
    expect(appendAttachment([{ ...att, url: "/u/b" }], att)).toHaveLength(1);
    expect(appendAttachment([{ kind: "link", url: "https://x" }], att)).toHaveLength(2);
  });

  test("groups pending files per entry in capture order", () => {
    const later = { ...upload, id: "u2", name: "b.jpg", createdAt: 20 };
    const other = { ...upload, id: "u3", entryId: "e2" };
    const map = pendingByEntry([later, upload, other]);
    expect(map.get("e1")?.map((p) => p.name)).toEqual(["a.jpg", "b.jpg"]);
    expect(map.get("e2")).toHaveLength(1);
    expect(map.get("e1")?.[0]).not.toHaveProperty("blob");
  });

  test("validates stored records", () => {
    expect(isPendingUpload(upload)).toBe(true);
    expect(isPendingUpload({ ...upload, blob: null })).toBe(false);
    expect(isPendingUpload("x")).toBe(false);
  });
});
