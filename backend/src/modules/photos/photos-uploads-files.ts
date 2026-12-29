import { existsSync, statSync } from "node:fs";
import { mkdir, open, rm } from "node:fs/promises";
import { dirname } from "node:path";
import type { PhotosStorage } from "./photos-storage";

export class PhotoUploadFiles {
  private readonly locks = new Map<string, Promise<unknown>>();
  private readonly hashers = new Map<string, { hasher: Bun.CryptoHasher; bytes: number }>();

  constructor(private readonly storage: PhotosStorage) {}

  written(uploadId: string): number {
    const path = this.storage.uploadPath(uploadId);
    return existsSync(path) ? statSync(path).size : 0;
  }

  async write(uploadId: string, position: number, data: Uint8Array): Promise<void> {
    const path = this.storage.uploadPath(uploadId);
    await mkdir(dirname(path), { recursive: true });
    const handle = await open(path, position === 0 ? "w" : "r+");
    try {
      let done = 0;
      while (done < data.byteLength) {
        const { bytesWritten } = await handle.write(data, done, data.byteLength - done, position + done);
        done += bytesWritten;
      }
    } catch (error) {
      await handle.truncate(position);
      throw error;
    } finally {
      await handle.close();
    }
    this.track(uploadId, position, data);
  }

  async sha256(uploadId: string, size: number): Promise<string> {
    const tracked = this.hashers.get(uploadId);
    this.hashers.delete(uploadId);
    if (tracked?.bytes === size) return tracked.hasher.digest("hex");
    const hasher = new Bun.CryptoHasher("sha256");
    for await (const chunk of Bun.file(this.storage.uploadPath(uploadId)).stream()) hasher.update(chunk);
    return hasher.digest("hex");
  }

  async flush(uploadId: string): Promise<void> {
    const handle = await open(this.storage.uploadPath(uploadId), "r+");
    try {
      await handle.sync();
    } finally {
      await handle.close();
    }
  }

  async remove(uploadId: string): Promise<void> {
    this.hashers.delete(uploadId);
    await rm(this.storage.uploadPath(uploadId), { force: true });
  }

  async exclusive<T>(uploadId: string, task: () => Promise<T>): Promise<T> {
    const previous = this.locks.get(uploadId) ?? Promise.resolve();
    const run = previous.then(task, task);
    const settled = run.then(
      () => undefined,
      () => undefined,
    );
    this.locks.set(uploadId, settled);
    try {
      return await run;
    } finally {
      if (this.locks.get(uploadId) === settled) this.locks.delete(uploadId);
    }
  }

  private track(uploadId: string, position: number, data: Uint8Array): void {
    if (position === 0) this.hashers.set(uploadId, { hasher: new Bun.CryptoHasher("sha256"), bytes: 0 });
    const tracked = this.hashers.get(uploadId);
    if (tracked?.bytes !== position) {
      this.hashers.delete(uploadId);
      return;
    }
    tracked.hasher.update(data);
    tracked.bytes += data.byteLength;
  }
}
