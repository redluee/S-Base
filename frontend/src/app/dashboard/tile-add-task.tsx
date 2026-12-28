"use client";

import { Plus } from "lucide-react";
import { focusQuickAdd } from "@/app/todo/quick-add";
import { originFrom, type SheetOrigin } from "@/components/motion/sheet-morph";
import { t } from "@/lib/lang";

/** The plus button in the todo tile. It focuses the field within the tap, which is what opens the keyboard on a phone. */
export function TileAddTask({ onAdd }: { onAdd: (origin: SheetOrigin) => void }) {
  return (
    <button
      type="button"
      aria-label={t("todo.add")}
      onClick={(e) => {
        focusQuickAdd();
        const dot = e.currentTarget.firstElementChild ?? e.currentTarget;
        onAdd(originFrom(dot, getComputedStyle(dot).backgroundColor));
      }}
      className="group/add pointer-events-auto -my-2 -mr-2 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-(--module-color)"
    >
      <span className="flex size-7 items-center justify-center rounded-full bg-brand text-zinc-950 transition-transform duration-150 group-hover/add:scale-110 group-active/add:scale-95">
        <Plus className="size-4" strokeWidth={2.5} aria-hidden="true" />
      </span>
    </button>
  );
}
