import { expect } from "bun:test";
import db from "../../db/client";
import {
  photoAssets,
  photoDevices,
  photoEvents,
  photoPairings,
  photoPlaces,
  photoTombstones,
  photoUploads,
} from "../../db/schema";
import { app } from "../../index";
import type { PhotoUploadDone, PhotoUploadStart } from "../../types/photos";

export function resetPhotos(): void {
  for (const table of [photoAssets, photoUploads, photoTombstones, photoEvents, photoPlaces]) db.delete(table).run();
  db.delete(photoDevices).run();
  db.delete(photoPairings).run();
}

export async function json<T>(res: Response | Promise<Response>, status = 200): Promise<T> {
  const response = await res;
  const body = await response.text();
  expect({ status: response.status, body: response.status === status ? "" : body }).toEqual({ status, body: "" });
  return JSON.parse(body) as T;
}

export const shaOf = (bytes: Uint8Array | string) => new Bun.CryptoHasher("sha256").update(bytes).digest("hex");

export function send(
  auth: string,
  method: string,
  path: string,
  body?: RequestInit["body"],
  headers: Record<string, string> = {},
): Promise<Response> {
  const credentials: Record<string, string> = auth.startsWith("Bearer ") ? { Authorization: auth } : { Cookie: auth };
  return app.handle(
    new Request(`http://localhost/api/photos${path}`, { method, headers: { ...credentials, ...headers }, body }),
  );
}

export const putChunk = (auth: string, uploadId: string, offset: number, bytes: Uint8Array) =>
  send(auth, "PUT", `/uploads/${uploadId}?offset=${offset}`, bytes, { "Content-Type": "application/octet-stream" });

export const startUpload = (auth: string, body: Record<string, unknown>) =>
  send(auth, "POST", "/uploads", JSON.stringify(body), { "Content-Type": "application/json" });

export async function uploadPhoto(auth: string, name: string, content = `${name}-${crypto.randomUUID()}`) {
  const bytes = new TextEncoder().encode(content);
  const started = await json<PhotoUploadStart>(startUpload(auth, { name, size: bytes.length, sha256: shaOf(bytes) }));
  if (started.status !== "ready") throw new Error(`Unexpected ${started.status}`);
  await json(putChunk(auth, started.uploadId, 0, bytes));
  const done = await json<PhotoUploadDone>(send(auth, "POST", `/uploads/${started.uploadId}/finish`));
  return done.assetId;
}

export const worker = (path: string, body: unknown, token = "test-worker-token") =>
  app.handle(
    new Request(`http://localhost/api/photos/worker${path}`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(body),
    }),
  );
