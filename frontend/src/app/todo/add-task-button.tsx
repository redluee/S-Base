"use client";

import { Plus } from "lucide-react";
import { originFrom, type SheetOrigin } from "@/components/motion/sheet-morph";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { focusQuickAdd } from "./quick-add";

/** The floating plus button. It focuses the field within the tap, which is what opens the keyboard on a phone. */
export function AddTaskButton({ open, onOpen }: { open: boolean; onOpen: (origin: SheetOrigin) => void }) {
  return (
    <button
      type="button"
      onClick={(e) => {
        focusQuickAdd();
        onOpen(originFrom(e.currentTarget, getComputedStyle(e.currentTarget).backgroundColor));
      }}
      aria-label={t("todo.add")}
      className={cn(
        "pointer-events-auto flex size-14 cursor-pointer items-center justify-center rounded-full bg-brand text-zinc-900 shadow-[0_0_2rem_#00e3a440] transition-[scale,opacity,box-shadow] ease-[cubic-bezier(0.23,1,0.32,1)] hover:shadow-[0_0_2rem_#00e3a480] active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand",
        open ? "pointer-events-none scale-75 opacity-0 duration-0" : "scale-100 opacity-100 delay-150 duration-300",
      )}
    >
      <Plus className="size-6" />
    </button>
  );
}
