"use client";

import { useCallback, useEffect, useMemo, useState, useSyncExternalStore } from "react";
import type { ListsSnapshot } from "@backend/types/lists";
import { apiErrorMessage } from "@/lib/api";
import { listsApi } from "@/lib/api/lists";
import { useUndoStack } from "@/components/motion/use-undo-stack";
import { haptic } from "@/components/motion/haptics";
import { createOnlineActions } from "./actions-online";
import { createRunActions } from "./actions-runs";
import { createWriteActions, type ActionContext } from "./actions-write";
import { EMPTY_DATA } from "./engine/data";
import { createListsEngine, type EngineState } from "./engine/engine";
import { LISTS_QUEUE_KEY } from "./engine/storage";
import { buildIndex } from "./engine/selectors";
import { type ListsStore } from "./lists-context";
import type { ListsActions, LoadStatus, UndoEntry } from "./store-types";
import { t } from "@/lib/lang";
import { browserStorage } from "@/lib/offline-storage";
import { oneTabAtATime } from "@/lib/one-tab";

const undoKey = (entry: UndoEntry) => entry.key;

export function useListsStore(initial: ListsSnapshot | null, userId: number): ListsStore {
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState<ReadonlySet<string>>(() => new Set());
  const [failedLoad, setFailedLoad] = useState(false);

  const [engine] = useState(() =>
    createListsEngine({
      api: listsApi,
      storage: browserStorage(userId),
      isOnline: () => typeof navigator === "undefined" || navigator.onLine !== false,
      initial,
      exclusive: (work) => oneTabAtATime(`${LISTS_QUEUE_KEY}_${userId}`, work),
    }),
  );
  const serverState = useMemo<EngineState>(
    () => ({ data: initial ?? EMPTY_DATA, loaded: initial !== null, offline: false, pending: false }),
    [initial],
  );
  const state = useSyncExternalStore(engine.subscribe, engine.getState, () => serverState);
  const undoStack = useUndoStack<UndoEntry>(undoKey);
  const { push, pop } = undoStack;

  useEffect(() => {
    engine.setEvents({
      onDropped: (err) => setError(apiErrorMessage(err, "lists.saveFailed")),
      onUnauthorized: () => setError(t("lists.sessionExpired")),
    });
  }, [engine]);

  useEffect(() => {
    const sync = () => {
      engine.refreshStatus();
      void engine.sync().then(() => setFailedLoad(!engine.getState().loaded));
    };
    const onVisible = () => {
      if (document.visibilityState === "visible") sync();
      else engine.persist();
    };
    sync();
    window.addEventListener("online", sync);
    window.addEventListener("offline", engine.refreshStatus);
    window.addEventListener("pagehide", engine.persist);
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      window.removeEventListener("online", sync);
      window.removeEventListener("offline", engine.refreshStatus);
      window.removeEventListener("pagehide", engine.persist);
      document.removeEventListener("visibilitychange", onVisible);
      engine.dispose();
    };
  }, [engine]);

  const actions = useMemo<ListsActions>(() => {
    const ctx: ActionContext = {
      commit: engine.commit,
      data: () => engine.getState().data,
      pushUndo: push,
    };
    const write = createWriteActions(ctx);
    const runs = createRunActions(ctx);
    const online = createOnlineActions({
      engine,
      data: ctx.data,
      busy: (id, on) =>
        setBusy((current) => {
          const next = new Set(current);
          if (on) next.add(id);
          else next.delete(id);
          return next;
        }),
      fail: (err) => setError(apiErrorMessage(err, "lists.saveFailed")),
    });
    return {
      ...write,
      ...runs,
      ...online,
      refresh: async () => {
        await engine.sync();
        setFailedLoad(!engine.getState().loaded);
      },
      clearError: () => setError(null),
    };
  }, [engine, push]);

  const runUndo = useCallback(() => {
    const entry = pop();
    if (!entry) return;
    haptic("tick");
    if (entry.kind === "delete") actions.restore(entry.entity, entry.id, entry.bundle);
    else if (entry.kind === "status") actions.patch("items", entry.itemId, { status: entry.from });
    else actions.reopenRun(entry.runId);
  }, [pop, actions]);

  const index = useMemo(() => buildIndex(state.data), [state.data]);
  const status: LoadStatus = state.loaded ? "ready" : failedLoad ? "error" : "loading";
  const undo = useMemo(
    () => ({ visible: undoStack.visible, seconds: undoStack.seconds, run: runUndo }),
    [undoStack.visible, undoStack.seconds, runUndo],
  );

  return useMemo(
    () => ({ data: state.data, index, status, error, offline: state.offline, pending: state.pending, busy, undo, actions }),
    [state, index, status, error, busy, undo, actions],
  );
}

