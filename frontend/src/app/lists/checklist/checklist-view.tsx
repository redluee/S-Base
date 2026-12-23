"use client";

import { checkDay } from "@backend/shared/lists";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { ItemRow } from "../shared/item-row";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";

export function ChecklistView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const run = index.openRun(list.id);
  const items = index.itemsOf(list.id);

  return (
    <>
      <PageHeader list={list} />
      <div className={`mt-5 divide-y divide-foreground/[0.06] overflow-hidden ${surface}`}>
        {items.length === 0 && <p className="p-6 text-center text-sm text-muted-foreground">{t("lists.view.empty")}</p>}
        {items.map((item) => {
          const schedule = (item.groupId && index.group(item.groupId)?.schedule) || "always";
          const day = checkDay(schedule);
          const checked = run?.checks.some((c) => c.itemId === item.id && c.day === day) ?? false;
          return (
            <ItemRow
              key={item.id}
              title={item.title}
              color={color}
              mode="toggle"
              checked={checked}
              onOpen={(origin) => ui.openItem(item.id, origin)}
              onComplete={() => actions.toggleCheck(list.id, item.id)}
            >
              <span className="truncate text-[15px] leading-snug text-foreground">{item.title}</span>
            </ItemRow>
          );
        })}
      </div>
      <FabBar>
        <AddFab list={list} />
      </FabBar>
    </>
  );
}
