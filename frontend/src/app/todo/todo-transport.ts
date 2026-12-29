"use client";

import type { TodoSnapshot, TodoTask } from "@backend/types/todo";
import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { todoApi, type TodoApi } from "@/lib/api/todo";
import { browserStorage } from "@/lib/offline-storage";
import { oneTabAtATime } from "@/lib/one-tab";
import { createTodoEngine } from "./todo-engine";
import { TODO_QUEUE_KEY } from "./todo-offline-storage";

export type TodoTransport = Omit<TodoApi, "count" | "history">;

export interface TodoTransportEvents {
  onRemap: (tempId: number, task: TodoTask) => void;
  onSynced: () => void;
  onSnapshot?: (snapshot: TodoSnapshot) => void;
}

export interface TodoTransportState {
  transport: TodoTransport;
  offline: boolean;
  pending: boolean;
}

const SERVER_STATUS = { offline: false, pending: false };

export function useTodoTransport(
  events: TodoTransportEvents,
  userId: number,
  initial: TodoSnapshot | null,
): TodoTransportState {
  const eventsRef = useRef(events);
  useEffect(() => {
    eventsRef.current = events;
  });

  const [engine] = useState(() =>
    createTodoEngine({
      api: todoApi,
      storage: browserStorage(userId),
      isOnline: () => typeof navigator === "undefined" || navigator.onLine !== false,
      initial,
      exclusive: (work) => oneTabAtATime(`${TODO_QUEUE_KEY}_${userId}`, work),
      events: () => ({
        onRemap: (tempId, task) => eventsRef.current.onRemap(tempId, task),
        onSynced: () => eventsRef.current.onSynced(),
        onSnapshot: (snapshot) => eventsRef.current.onSnapshot?.(snapshot),
      }),
    }),
  );

  useEffect(() => {
    const sync = () => {
      engine.refreshStatus();
      void engine.sync();
    };
    const onVisible = () => {
      if (document.visibilityState === "visible") sync();
    };
    sync();
    window.addEventListener("online", sync);
    window.addEventListener("offline", engine.refreshStatus);
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      window.removeEventListener("online", sync);
      window.removeEventListener("offline", engine.refreshStatus);
      document.removeEventListener("visibilitychange", onVisible);
      engine.dispose();
    };
  }, [engine]);

  const status = useSyncExternalStore(engine.subscribe, engine.getStatus, () => SERVER_STATUS);
  return { transport: engine.transport, offline: status.offline, pending: status.pending };
}
