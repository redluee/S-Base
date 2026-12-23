"use client";

import { ITEM_STATUSES, type ItemStatus } from "@backend/shared/lists";
import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useLists } from "../lists-context";
import { tint } from "../shared/list-theme";

interface Props {
  item: ListItem;
  color: string;
  only?: readonly ItemStatus[];
}

export function StatusPicker({ item, color, only = ITEM_STATUSES }: Props) {
  const { actions } = useLists();
  return (
    <div role="radiogroup" aria-label={t("lists.collection.card.status")} className="flex gap-1 rounded-xl bg-foreground/[0.04] p-1">
      {only.map((status) => {
        const active = item.status === status;
        return (
          <button
            key={status}
            type="button"
            role="radio"
            aria-checked={active}
            onClick={() => !active && actions.setStatus(item.id, status)}
            className={cn(
              "min-h-11 flex-1 rounded-lg text-sm font-medium transition-[background-color,color,scale] duration-150 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-brand motion-reduce:transition-none",
              active ? "text-foreground ring-1 ring-foreground/15" : "text-muted-foreground hover:text-foreground",
            )}
            style={active ? { backgroundColor: tint(color, 22) } : undefined}
          >
            {t(`lists.status.${status}`)}
          </button>
        );
      })}
    </div>
  );
}
