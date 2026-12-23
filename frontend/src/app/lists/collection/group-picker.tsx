"use client";

import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { Chip } from "@/components/motion/chip";
import { useLists } from "../lists-context";

export function GroupPicker({ item }: { item: ListItem }) {
  const { index, actions } = useLists();
  const groups = index.groupsOf(item.listId);
  if (groups.length === 0) return null;
  const current = item.groupId && index.group(item.groupId) ? item.groupId : null;
  return (
    <div>
      <span className="mb-1 block text-xs font-medium text-muted-foreground">{t("lists.collection.card.group")}</span>
      <div role="group" aria-label={t("lists.collection.card.group")} className="flex flex-wrap gap-1.5">
        <Chip active={current === null} onClick={() => current !== null && actions.moveItem(item.id, null)}>
          {t("lists.collection.plain.ungrouped")}
        </Chip>
        {groups.map((group) => (
          <Chip key={group.id} active={current === group.id} onClick={() => current !== group.id && actions.moveItem(item.id, group.id)}>
            {group.name}
          </Chip>
        ))}
      </div>
    </div>
  );
}
