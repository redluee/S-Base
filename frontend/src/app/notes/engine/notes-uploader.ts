import type { Attachment, NotesItem, NotesItemOf } from "@backend/shared/notes";
import type { NotesFileResult } from "@backend/types/notes";
import type { PendingUploadStorage } from "./pending-uploads-db";
import {
  afterUploadFailure,
  appendAttachment,
  asEntry,
  attachmentFromUpload,
  newPendingUpload,
  type PendingUpload,
  type PendingUploadMeta,
  pendingByEntry,
  uploadDecision,
} from "./pending-uploads";

export interface NotesUploaderOptions {
  storage: PendingUploadStorage | null;
  upload(file: File): Promise<NotesFileResult>;
  getItem(id: string): NotesItem | undefined;
  update(entry: NotesItemOf<"entry">, attachments: Attachment[]): void;
  isOnline(): boolean;
  isReady(): boolean;
  now?: () => number;
  uuid?: () => string;
}

export type PendingUploadsSnapshot = ReadonlyMap<string, readonly PendingUploadMeta[]>;

export function createNotesUploader(options: NotesUploaderOptions) {
  const { storage } = options;
  const now = options.now ?? (() => Date.now());
  const uuid = options.uuid ?? (() => crypto.randomUUID());
  const pending = new Map<string, PendingUpload>();
  const listeners = new Set<() => void>();
  let snapshot: PendingUploadsSnapshot = new Map();
  let loading: Promise<void> | null = null;
  let running: Promise<void> | null = null;

  const publish = () => {
    snapshot = pendingByEntry(pending.values());
    for (const listener of listeners) listener();
  };

  const store = async (upload: PendingUpload) => {
    pending.set(upload.id, upload);
    await storage?.put(upload).catch(() => undefined);
  };

  const drop = async (id: string) => {
    pending.delete(id);
    await storage?.remove(id).catch(() => undefined);
  };

  async function loadOnce(): Promise<void> {
    const stored = await storage?.all().catch(() => []);
    for (const upload of stored ?? []) if (!pending.has(upload.id)) pending.set(upload.id, upload);
    publish();
  }

  const load = () => {
    loading ??= loadOnce();
    return loading;
  };

  async function queue(entryId: string, files: readonly File[]): Promise<void> {
    for (const file of files) await store(newPendingUpload(entryId, file, file, uuid(), now()));
    publish();
  }

  async function send(upload: PendingUpload): Promise<void> {
    const decision = uploadDecision(upload, options.getItem(upload.entryId), now());
    if (decision === "wait") return;
    if (decision === "drop") return drop(upload.id);
    try {
      const file = new File([upload.blob], upload.name, { type: upload.mime });
      const attachment = attachmentFromUpload(await options.upload(file), file);
      const entry = asEntry(options.getItem(upload.entryId));
      if (!entry || entry.deletedAt !== null) return drop(upload.id);
      options.update(entry, appendAttachment(entry.data.attachments, attachment));
    } catch {
      await store(afterUploadFailure(upload, now()));
      return;
    }
    await drop(upload.id);
  }

  async function runFlush(): Promise<void> {
    await load();
    if (!options.isReady()) return;
    for (const upload of [...pending.values()]) {
      if (!options.isOnline()) break;
      await send(upload);
    }
    publish();
  }

  function flush(): Promise<void> {
    running ??= runFlush().finally(() => {
      running = null;
    });
    return running;
  }

  return {
    load,
    queue,
    flush,
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getSnapshot: () => snapshot,
  };
}

export type NotesUploader = ReturnType<typeof createNotesUploader>;
