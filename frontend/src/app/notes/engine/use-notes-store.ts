"use client";

import type { NotesType } from "@backend/shared/notes";
import { useEffect, useMemo, useSyncExternalStore } from "react";
import { notesApi } from "@/lib/api/notes";
import type { NotesStore } from "../store-types";
import { createNotesEngine, type NotesSnapshot } from "./notes-engine";
import { itemsOfType } from "./notes-local";
import { indexedDbPersistence } from "./notes-storage";
import { createNotesUploader, type PendingUploadsSnapshot } from "./notes-uploader";
import { indexedDbUploadStorage } from "./pending-uploads-db";

const SYNC_INTERVAL = 30_000;
const NO_UPLOADS: PendingUploadsSnapshot = new Map();
const isOnline = () => typeof navigator === "undefined" || navigator.onLine !== false;

const SERVER_SNAPSHOT: NotesSnapshot = {
  ready: false,
  items: new Map(),
  syncState: "idle",
  pendingCount: 0,
  failedCount: 0,
  failed: [],
  lastContext: null,
};

export function useNotesStore(userId: number): NotesStore {
  const { engine, uploader } = useMemo(() => {
    const engine = createNotesEngine({ api: notesApi, persistence: indexedDbPersistence(userId), isOnline });
    const uploader = createNotesUploader({
      storage: indexedDbUploadStorage(userId),
      upload: notesApi.uploadFile,
      getItem: (id) => engine.getSnapshot().items.get(id),
      update: (entry, attachments) => engine.update(entry, { data: { attachments } }),
      isOnline,
      isReady: () => engine.getSnapshot().ready,
      lock: async (task) => {
        if (typeof navigator !== "undefined" && "locks" in navigator) {
          await navigator.locks.request(`notes-uploads-${userId}`, () => task());
        } else await task();
      },
    });
    return { engine, uploader };
  }, [userId]);

  useEffect(() => {
    let active = true;
    const flush = () => uploader.flush().then(() => engine.sync(false));
    const sync = () => {
      engine.refreshStatus();
      void engine.sync().then(flush);
    };
    const onVisible = () => {
      if (document.visibilityState === "visible") sync();
    };
    void uploader.load();
    void engine.load().then(() => {
      if (active) sync();
    });
    const timer = window.setInterval(() => void engine.sync(false).then(flush), SYNC_INTERVAL);
    window.addEventListener("online", sync);
    window.addEventListener("offline", engine.refreshStatus);
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      active = false;
      window.clearInterval(timer);
      window.removeEventListener("online", sync);
      window.removeEventListener("offline", engine.refreshStatus);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [engine, uploader]);

  const snapshot = useSyncExternalStore(engine.subscribe, engine.getSnapshot, () => SERVER_SNAPSHOT);
  const pendingUploads = useSyncExternalStore(uploader.subscribe, uploader.getSnapshot, () => NO_UPLOADS);

  return useMemo<NotesStore>(
    () => ({
      ...snapshot,
      pendingUploads,
      ofType: <T extends NotesType>(type: T) => itemsOfType(snapshot.items, type),
      get: (id) => snapshot.items.get(id),
      create: engine.create,
      update: engine.update,
      archive: engine.archive,
      unarchive: engine.unarchive,
      remove: engine.remove,
      restore: engine.restore,
      purge: async (item) => {
        await engine.purge(item);
        await uploader.discardEntry(item.id);
      },
      versions: engine.versions,
      resolveConflict: engine.resolveConflict,
      searchLocal: engine.searchLocal,
      setLastContext: engine.setLastContext,
      syncNow: () => engine.sync(),
      retryFailed: engine.retryFailed,
      discardFailed: engine.discardFailed,
      queueUploads: async (entryId, files) => {
        await uploader.queue(entryId, files);
        if (isOnline()) void uploader.flush().then(() => engine.sync(false));
      },
      discardUpload: uploader.discard,
    }),
    [snapshot, pendingUploads, engine, uploader],
  );
}
