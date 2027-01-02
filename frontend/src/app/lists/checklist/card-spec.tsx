"use client";

import { t } from "@/lib/lang";
import { Chip } from "@/components/motion/chip";
import { useLists } from "../lists-context";
import type { CardExtraProps, CardSpec } from "../shared/card-spec";
import { scheduleLabel } from "../shared/schedule-picker";

function GroupMove({ item }: CardExtraProps) {
  const { index, actions } = useLists();
  const groups = index.groupsOf(item.listId);
  if (groups.length === 0) return null;
  return (
    <section aria-label={t("lists.checklist.card.group")}>
      <h3 className="min-h-11 px-1 py-3 text-xs text-muted-foreground">{t("lists.checklist.card.group")}</h3>
      <div className="-mx-1 flex flex-wrap gap-2 px-1 py-1.5">
        <Chip active={item.groupId === null} onClick={() => actions.moveItem(item.id, null)}>
          {t("lists.checklist.loose")}
        </Chip>
        {groups.map((group) => (
          <Chip key={group.id} active={item.groupId === group.id} onClick={() => actions.moveItem(item.id, group.id)}>
            {group.name}
            <span className="text-[11px] font-normal text-muted-foreground/70 light:text-muted-foreground">{scheduleLabel(group.schedule)}</span>
          </Chip>
        ))}
      </div>
    </section>
  );
}

export const checklistCardSpec: CardSpec = {
  features: { image: false, link: false, notes: true },
  After: GroupMove,
};
