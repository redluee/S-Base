import { PHOTO_CHUNK_BYTES, PHOTO_MAX_BYTES, photoKindOf } from "@backend/shared/photos";
import { USER_CHANGED_KEY } from "@backend/shared/session";
import type { UploadInput, UploadItem, UploadSnapshot, UploadState, UploadTransport } from "./upload-types";

export type { UploadInput, UploadItem, UploadSnapshot, UploadState, UploadTransport } from "./upload-types";

export interface UploadEngineOptions {
  concurrency?: number;
  chunkBytes?: number;
  hashLimit?: number;
  maxAttempts?: number;
  sleep?: (ms: number) => Promise<void>;
  hash?: (buffer: ArrayBuffer) => Promise<string | undefined>;
  /** Called for every file that reached the server. */
  onUploaded?: () => void;
}

interface Job {
  item: UploadItem;
  input: UploadInput;
  eventId?: string;
  sha256?: string;
  uploadId?: string;
  finishing?: boolean;
  abort: AbortController;
  running: boolean;
}

interface Failure {
  status?: number;
  message?: string;
  data?: { offset?: unknown; error?: unknown };
}

const RETRYABLE = [0, 404, 408, 409, 429];
const FINISHED: UploadState[] = ["done", "duplicate", "deleted", "unsupported"];

export async function sha256Hex(buffer: ArrayBuffer): Promise<string | undefined> {
  if (!globalThis.crypto?.subtle) return undefined;
  const digest = await crypto.subtle.digest("SHA-256", buffer);
  return [...new Uint8Array(digest)].map((byte) => byte.toString(16).padStart(2, "0")).join("");
}

export const backoffMs = (attempt: number) => Math.min(30_000, 1000 * 2 ** (attempt - 1));

export class UploadEngine {
  private jobs: Job[] = [];
  private listeners = new Set<() => void>();
  private snapshot: UploadSnapshot;
  private online = true;
  private active = 0;
  private counter = 0;
  private options: Required<Omit<UploadEngineOptions, "onUploaded">> & Pick<UploadEngineOptions, "onUploaded">;

  constructor(
    private transport: UploadTransport,
    options: UploadEngineOptions = {},
  ) {
    this.options = {
      concurrency: 3,
      chunkBytes: PHOTO_CHUNK_BYTES,
      hashLimit: 64 * 1024 * 1024,
      maxAttempts: 6,
      sleep: (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
      hash: sha256Hex,
      ...options,
    };
    this.snapshot = this.build();
  }

  subscribe = (listener: () => void) => {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  };

  getSnapshot = () => this.snapshot;

  add(inputs: UploadInput[], target: { eventId?: string } = {}): void {
    for (const input of inputs) {
      const { file } = input;
      const signature = `${input.folder ?? ""}/${file.name}:${file.size}:${file.lastModified}:${target.eventId ?? ""}`;
      const existing = this.jobs.find((job) => job.item.key.endsWith(signature));
      if (existing && !FINISHED.includes(existing.item.state) && existing.item.state !== "error") continue;
      this.counter += 1;
      const item: UploadItem = { key: `${this.counter}|${signature}`, name: file.name, size: file.size, state: "queued", sent: 0 };
      if (!photoKindOf(file.name) || file.size === 0) item.state = "unsupported";
      else if (file.size > PHOTO_MAX_BYTES) Object.assign(item, { state: "error", error: "upload.tooLarge" });
      this.jobs = this.jobs.filter((job) => job !== existing);
      this.jobs.push({ item, input, eventId: target.eventId, abort: new AbortController(), running: false });
    }
    this.emit();
    this.pump();
  }

  setOnline(online: boolean): void {
    this.online = online;
    this.emit();
    if (online) this.pump();
  }

  retryFailed(): void {
    for (const job of this.jobs) {
      if (job.item.state === "error" && job.item.size <= PHOTO_MAX_BYTES) this.patch(job, { state: "queued", error: undefined });
    }
    this.pump();
  }

  cancel(key: string): void {
    const job = this.jobs.find((candidate) => candidate.item.key === key);
    if (!job) return;
    this.drop([job]);
  }

  cancelAll(): void {
    this.drop(this.jobs.filter((job) => !FINISHED.includes(job.item.state)));
  }

  /** Forgets everything, for example because someone else uses the page now. */
  reset(): void {
    this.drop(this.jobs);
  }

  clearFinished(): void {
    this.jobs = this.jobs.filter((job) => !FINISHED.includes(job.item.state));
    this.emit();
  }

  private drop(jobs: Job[]): void {
    const gone = new Set(jobs);
    this.jobs = this.jobs.filter((job) => !gone.has(job));
    for (const job of jobs) {
      job.abort.abort();
      if (job.uploadId && !FINISHED.includes(job.item.state)) void this.transport.cancel?.(job.uploadId)?.catch(() => {});
    }
    this.emit();
  }

  private pump(): void {
    while (this.online && this.active < this.options.concurrency) {
      const job = this.jobs.find((candidate) => !candidate.running && candidate.item.state === "queued");
      if (!job) return;
      job.running = true;
      this.active += 1;
      void this.run(job).finally(() => {
        job.running = false;
        this.active -= 1;
        this.pump();
      });
    }
  }

  private async run(job: Job): Promise<void> {
    const progress = { attempts: 0 };
    while (!job.abort.signal.aborted) {
      try {
        await this.attempt(job, progress);
        return;
      } catch (reason) {
        if (job.abort.signal.aborted) return;
        if (!this.online) return this.patch(job, { state: "queued" });
        const failure = reason as Failure;
        const status = failure.status ?? 0;
        progress.attempts += 1;
        const retry = failure.data?.error !== USER_CHANGED_KEY && (status >= 500 || RETRYABLE.includes(status));
        if (!retry || progress.attempts >= this.options.maxAttempts) {
          return this.patch(job, { state: "error", error: failure.message });
        }
        this.patch(job, { state: "waiting" });
        await this.options.sleep(backoffMs(progress.attempts));
        if (!this.online) return this.patch(job, { state: "queued" });
      }
    }
  }

  private async attempt(job: Job, progress: { attempts: number }): Promise<void> {
    const { file, folder } = job.input;
    if (job.sha256 === undefined && file.size <= this.options.hashLimit) {
      this.patch(job, { state: "hashing" });
      job.sha256 = await this.options.hash(await file.arrayBuffer());
    }
    const start = await this.transport.start({
      name: file.name,
      size: file.size,
      sha256: job.sha256,
      modifiedAt: file.lastModified ? new Date(file.lastModified).toISOString() : undefined,
      folder,
      eventId: job.eventId,
    });
    if (job.abort.signal.aborted) return;
    if (start.status !== "ready") {
      return this.complete(job, start.status === "duplicate" && job.finishing ? "done" : start.status);
    }

    job.uploadId = start.uploadId;
    const size = Math.min(start.chunkBytes || this.options.chunkBytes, this.options.chunkBytes);
    let offset = start.offset;
    this.patch(job, { state: "uploading", sent: offset });
    while (offset < file.size) {
      const chunk = file.slice(offset, Math.min(file.size, offset + size));
      try {
        offset = (await this.transport.chunk(start.uploadId, offset, chunk, job.abort.signal)).offset;
        progress.attempts = 0;
      } catch (reason) {
        const failure = reason as Failure;
        const expected = failure.status === 409 ? failure.data?.offset : undefined;
        if (typeof expected !== "number" || expected === offset) throw reason;
        offset = expected;
      }
      if (job.abort.signal.aborted) return;
      this.patch(job, { sent: offset });
    }
    job.finishing = true;
    const result = await this.transport.finish(start.uploadId);
    this.complete(job, result.status === "created" ? "done" : "duplicate");
  }

  private complete(job: Job, state: "done" | "duplicate" | "deleted"): void {
    this.patch(job, { state, sent: job.item.size });
    if (state !== "deleted") this.options.onUploaded?.();
  }

  private patch(job: Job, patch: Partial<UploadItem>): void {
    job.item = { ...job.item, ...patch };
    this.emit();
  }

  private build(): UploadSnapshot {
    const items = this.jobs.map((job) => job.item);
    const count = (...states: UploadState[]) => items.filter((item) => states.includes(item.state)).length;
    const counted = items.filter((item) => item.state !== "unsupported" && item.state !== "error");
    return {
      items,
      online: this.online,
      pending: count("queued", "hashing", "uploading", "waiting"),
      done: count("done"),
      duplicates: count("duplicate"),
      failed: count("error", "unsupported"),
      sentBytes: counted.reduce((sum, item) => sum + item.sent, 0),
      totalBytes: counted.reduce((sum, item) => sum + item.size, 0),
    };
  }

  private emit(): void {
    this.snapshot = this.build();
    for (const listener of this.listeners) listener();
  }
}
