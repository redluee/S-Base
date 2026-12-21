"use client";

import type { NotesType } from "@backend/shared/notes";
import { useEffect, useMemo, useSyncExternalStore } from "react";
import { notesApi } from "@/lib/api/notes";
import type { NotesStore } from "../store-types";
import { createNotesEngine, type NotesSnapshot } from "./notes-engine";
import { itemsOfType } from "./notes-local";
import { indexedDbPersistence } from "./notes-storage";

const SYNC_INTERVAL = 30_000;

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
  const engine = useMemo(
    () =>
      createNotesEngine({
        api: notesApi,
        persistence: indexedDbPersistence(userId),
        isOnline: () => typeof navigator === "undefined" || navigator.onLine !== false,
      }),
    [userId],
  );

  useEffect(() => {
    let active = true;
    const sync = () => {
      engine.refreshStatus();
      void engine.sync();
    };
    const onVisible = () => {
      if (document.visibilityState === "visible") sync();
    };
    void engine.load().then(() => {
      if (active) sync();
    });
    const timer = window.setInterval(() => void engine.sync(false), SYNC_INTERVAL);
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
  }, [engine]);

  const snapshot = useSyncExternalStore(engine.subscribe, engine.getSnapshot, () => SERVER_SNAPSHOT);

  return useMemo<NotesStore>(
    () => ({
      ...snapshot,
      ofType: <T extends NotesType>(type: T) => itemsOfType(snapshot.items, type),
      get: (id) => snapshot.items.get(id),
      create: engine.create,
      update: engine.update,
      archive: engine.archive,
      unarchive: engine.unarchive,
      remove: engine.remove,
      restore: engine.restore,
      purge: engine.purge,
      versions: engine.versions,
      resolveConflict: engine.resolveConflict,
      searchLocal: engine.searchLocal,
      setLastContext: engine.setLastContext,
      syncNow: () => engine.sync(),
      retryFailed: engine.retryFailed,
      discardFailed: engine.discardFailed,
    }),
    [snapshot, engine],
  );
}
