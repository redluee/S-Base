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
  retryLater,
  uploadDecision,
} from "./pending-uploads";

export interface NotesUploaderOptions {
  storage: PendingUploadStorage | null;
  upload(file: File): Promise<NotesFileResult>;
  getItem(id: string): NotesItem | undefined;
  update(entry: NotesItemOf<"entry">, attachments: Attachment[]): Promise<void> | void;
  isOnline(): boolean;
  isReady(): boolean;
  now?: () => number;
  uuid?: () => string;
  lock?: (task: () => Promise<void>) => Promise<void>;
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
  let again = false;
  const unsaved = new Set<string>();

  const publish = () => {
    snapshot = pendingByEntry(pending.values());
    for (const listener of listeners) listener();
  };

  const store = async (upload: PendingUpload) => {
    pending.set(upload.id, upload);
    unsaved.add(upload.id);
    try {
      await storage?.put(upload);
      unsaved.delete(upload.id);
    } catch {
      unsaved.add(upload.id);
    }
  };

  const drop = async (id: string) => {
    pending.delete(id);
    unsaved.delete(id);
    await storage?.remove(id).catch(() => undefined);
  };

  async function refresh(): Promise<void> {
    if (!storage) return;
    const stored = await storage.all().catch(() => null);
    if (!stored) return;
    const kept = [...unsaved].flatMap((id) => pending.get(id) ?? []);
    pending.clear();
    for (const upload of [...stored, ...kept]) pending.set(upload.id, upload);
  }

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

  async function uploadFile(upload: PendingUpload): Promise<PendingUpload | null> {
    try {
      const file = new File([upload.blob], upload.name, { type: upload.mime });
      const attachment = attachmentFromUpload(await options.upload(file), file);
      const uploaded = { ...upload, attachment, attempts: 0, nextAttempt: 0 };
      await store(uploaded);
      return uploaded;
    } catch (error) {
      await store(afterUploadFailure(upload, error, now()));
      return null;
    }
  }

  async function send(upload: PendingUpload): Promise<void> {
    const decision = uploadDecision(upload, options.getItem(upload.entryId), now());
    if (decision === "wait") return;
    if (decision === "drop") return drop(upload.id);
    const ready = decision === "attach" ? upload : await uploadFile(upload);
    if (!ready?.attachment) return;
    const entry = asEntry(options.getItem(upload.entryId));
    if (!entry) return;
    try {
      await options.update(entry, appendAttachment(entry.data.attachments, ready.attachment));
    } catch {
      await store(retryLater(ready, now()));
      return;
    }
    await drop(upload.id);
  }

  async function runFlush(): Promise<void> {
    await load();
    if (!options.isReady()) return;
    await refresh();
    for (const upload of [...pending.values()]) {
      if (!options.isOnline()) break;
      await send(upload);
    }
    publish();
  }

  async function loop(): Promise<void> {
    do {
      again = false;
      await (options.lock ? options.lock(runFlush) : runFlush());
    } while (again);
  }

  async function discard(id: string): Promise<void> {
    await drop(id);
    publish();
  }

  async function discardEntry(entryId: string): Promise<void> {
    await load();
    await refresh();
    for (const upload of [...pending.values()]) if (upload.entryId === entryId) await drop(upload.id);
    publish();
  }

  function flush(): Promise<void> {
    if (running) {
      again = true;
      return running;
    }
    running = loop().finally(() => {
      running = null;
    });
    return running;
  }

  return {
    load,
    queue,
    flush,
    discard,
    discardEntry,
    subscribe(listener: () => void) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getSnapshot: () => snapshot,
  };
}

export type NotesUploader = ReturnType<typeof createNotesUploader>;
