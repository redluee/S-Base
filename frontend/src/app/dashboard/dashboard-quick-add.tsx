"use client";

import { useMemo, useState } from "react";
import { AddTaskButton } from "@/app/todo/add-task-button";
import { QuickAdd } from "@/app/todo/quick-add";
import { TodoUiContext, type TodoUi } from "@/app/todo/todo-ui";
import { useTodoStore } from "@/app/todo/use-todo-store";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { InlineAlert } from "@/components/ui/inline-alert";

const noop = () => {};

/** Adds a task without leaving the dashboard, with the same sheet and offline queue as the todo page. */
export function DashboardQuickAdd({ userId, onAdded }: { userId: number; onAdded: () => void }) {
  const store = useTodoStore(null, userId);
  const [origin, setOrigin] = useState<SheetOrigin | "instant" | null>(null);
  const open = origin !== null;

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
      openQuickAdd: setOrigin,
      openHistory: noop,
      openManage: noop,
      closeOverlays: () => setOrigin(null),
      overlayOpen: open,
    }),
    [store, open, onAdded],
  );

  return (
    <TodoUiContext.Provider value={ui}>
      {store.error && (
        <button type="button" className="fixed inset-x-4 top-4 z-50 mx-auto max-w-md rounded-lg bg-black text-left" onClick={store.actions.clearError}>
          <InlineAlert>{store.error}</InlineAlert>
        </button>
      )}
      <div className="pointer-events-none fixed inset-x-0 bottom-0 z-30 mx-auto flex w-full max-w-[82rem] justify-end px-4 pb-[max(1.25rem,env(safe-area-inset-bottom))] sm:px-6 lg:px-10">
        <AddTaskButton open={open} onOpen={setOrigin} />
      </div>
      <QuickAdd open={open} origin={origin} onClose={() => setOrigin(null)} />
    </TodoUiContext.Provider>
  );
}
