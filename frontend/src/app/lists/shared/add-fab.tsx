"use client";

import { Plus } from "lucide-react";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { originFrom } from "@/components/motion/sheet-morph";
import { useListsUi, type QuickAddRequest } from "../lists-ui";
import { focusQuickAdd } from "./quick-add";
import { listColor } from "./list-theme";

interface Props {
  list: SList;
  request?: Omit<QuickAddRequest, "listId">;
}

export function AddFab({ list, request }: Props) {
  const ui = useListsUi();
  const hidden = ui.quickAddOpen;
  const color = listColor(list);
  return (
    <button
      type="button"
      aria-label={t(`lists.add.${list.kind}`)}
      onClick={(e) => {
        focusQuickAdd();
        ui.openQuickAdd({ ...request, listId: list.id }, originFrom(e.currentTarget, getComputedStyle(e.currentTarget).backgroundColor));
      }}
      className={cn(
        "pointer-events-auto flex size-14 items-center justify-center rounded-full text-zinc-900 transition-[scale,opacity] ease-[cubic-bezier(0.23,1,0.32,1)] active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand",
        hidden ? "pointer-events-none scale-75 opacity-0 duration-0" : "scale-100 opacity-100 duration-300",
      )}
      style={{ backgroundColor: color }}
    >
      <Plus className="size-6" />
    </button>
  );
}
