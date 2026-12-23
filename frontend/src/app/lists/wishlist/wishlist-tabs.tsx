"use client";

import { Users } from "lucide-react";
import type { ListGroup, ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { Chip, ChipCount } from "@/components/motion/chip";
import { FILTER_ALL, FILTER_NONE, openCount } from "./wishlist-state";

interface Props {
  groups: ListGroup[];
  items: ListItem[];
  filter: string;
  onFilter: (filter: string) => void;
  onManage: () => void;
}

export function WishlistTabs({ groups, items, filter, onFilter, onManage }: Props) {
  const ungrouped = openCount(items, FILTER_NONE);
  const tab = (id: string, label: string) => (
    <Chip key={id} active={filter === id} onClick={() => onFilter(id)}>
      {label}
      <ChipCount value={openCount(items, id)} active={filter === id} />
    </Chip>
  );
  return (
    <div
      role="group"
      aria-label={t("lists.wishlist.people")}
      className="-mx-4 mt-4 flex gap-2 overflow-x-auto px-4 py-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
    >
      {tab(FILTER_ALL, t("lists.wishlist.all"))}
      {groups.map((group) => tab(group.id, group.name))}
      {groups.length > 0 && ungrouped > 0 && tab(FILTER_NONE, t("lists.wishlist.nobody"))}
      <button
        type="button"
        onClick={onManage}
        aria-label={t("lists.wishlist.managePeople")}
        title={t("lists.wishlist.managePeople")}
        className="relative inline-flex h-8 shrink-0 items-center gap-1.5 rounded-lg px-2.5 text-[13px] text-muted-foreground transition-colors before:absolute before:inset-x-0 before:-inset-y-1.5 before:content-[''] hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        <Users className="size-3.5" aria-hidden="true" />
        {groups.length === 0 && t("lists.wishlist.addPerson")}
      </button>
    </div>
  );
}
