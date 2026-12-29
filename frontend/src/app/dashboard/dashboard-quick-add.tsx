"use client";

import { useEffect, useMemo, useRef } from "react";
import { QuickAdd } from "@/app/todo/quick-add";
import { TodoUiContext, type TodoUi } from "@/app/todo/todo-ui";
import { useTodoStore } from "@/app/todo/use-todo-store";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";

const noop = () => {};

/** Adds a task without leaving the dashboard, with the same sheet and offline queue as the todo page. */
export function DashboardQuickAdd({ userId, origin, onOpen, onClose, onAdded }: {
  userId: number;
  origin: SheetOrigin | "instant" | null;
  onOpen: (origin: SheetOrigin | "instant") => void;
  onClose: () => void;
  onAdded: () => void;
}) {
  const store = useTodoStore(null, userId);
  const { pending } = store;
  const wasPending = useRef(false);
  const open = origin !== null;

  useEffect(() => {
    if (wasPending.current && !pending) onAdded();
    wasPending.current = pending;
  }, [pending, onAdded]);

  const ui = useMemo<TodoUi>(
    () => ({
      store: {
        ...store,
        actions: {
          ...store.actions,
          create: async (input) => {
            const task = await store.actions.create(input);
            if (task) onAdded();
            return task;
          },
        },
      },
      openTask: noop,
      openQuickAdd: onOpen,
      openHistory: noop,
      openManage: noop,
      closeOverlays: onClose,
      overlayOpen: open,
    }),
    [store, open, onOpen, onClose, onAdded],
  );

  return (
    <TodoUiContext.Provider value={ui}>
      {store.error && (
        <button type="button" className="fixed inset-x-4 top-4 z-50 mx-auto max-w-md rounded-lg bg-black text-left" onClick={store.actions.clearError}>
          <InlineAlert>{store.error}</InlineAlert>
        </button>
      )}
      <div role="status" className="pointer-events-none stick-bottom fixed inset-x-4 bottom-4 z-30 flex justify-center">
        {pending && !store.error && (
          <p className="rounded-full bg-card px-4 py-2 text-center text-sm text-foreground ring-1 ring-border">{t("dashboard.todo.pending")}</p>
        )}
      </div>
      <QuickAdd open={open} origin={origin} onClose={onClose} />
    </TodoUiContext.Provider>
  );
}
