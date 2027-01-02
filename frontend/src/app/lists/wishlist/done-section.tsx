"use client";

import { useId, useState } from "react";
import { ChevronDown } from "lucide-react";
import type { ListGroup, ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { surface } from "../shared/list-theme";
import { WishRow } from "./wish-row";

interface Props {
  items: ListItem[];
  groups: ListGroup[];
  color: string;
  showPerson: boolean;
}

export function DoneSection({ items, groups, color, showPerson }: Props) {
  const [open, setOpen] = useState(false);
  const panel = useId();
  if (items.length === 0) return null;
  return (
    <section className="mt-6" aria-label={t("lists.wishlist.done")}>
      <button
        type="button"
        aria-expanded={open}
        aria-controls={panel}
        onClick={() => setOpen((value) => !value)}
        className="flex min-h-11 w-full items-center gap-2 rounded-lg px-1 text-left text-sm text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
      >
        <ChevronDown className={cn("size-4 transition-transform duration-200 motion-reduce:transition-none", !open && "-rotate-90")} aria-hidden="true" />
        {t("lists.wishlist.done")}
        <span className="tabular-nums text-muted-foreground/60 light:text-muted-foreground">{items.length}</span>
      </button>
      <div
        id={panel}
        inert={!open}
        className={cn(
          "grid transition-[grid-template-rows,opacity] duration-300 ease-[cubic-bezier(0.23,1,0.32,1)] motion-reduce:transition-none",
          open ? "grid-rows-[1fr] opacity-100" : "grid-rows-[0fr] opacity-0",
        )}
      >
        <div className="min-h-0 overflow-hidden">
          <ul className={cn("mt-1 divide-y divide-foreground/[0.06] overflow-hidden", surface)}>
            {items.map((item) => (
              <li key={item.id}>
                <WishRow item={item} color={color} group={groups.find((g) => g.id === item.groupId)} showPerson={showPerson} done />
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  );
}
