"use client";

import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { ItemRow } from "../shared/item-row";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { displayTitle } from "../shared/parsers";

export function CollectionView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const items = index.itemsOf(list.id);

  return (
    <>
      <PageHeader list={list} />
      <div className={`mt-5 divide-y divide-foreground/[0.06] overflow-hidden ${surface}`}>
        {items.length === 0 && <p className="p-6 text-center text-sm text-muted-foreground">{t("lists.view.empty")}</p>}
        {items.map((item) => {
          const title = displayTitle(item);
          return (
            <ItemRow
              key={item.id}
              title={title}
              color={color}
              checked={item.status === "done"}
              onOpen={(origin) => ui.openItem(item.id, origin)}
              onComplete={() => actions.complete(item.id)}
              onDelete={() => actions.remove("items", item.id)}
            >
              <span className="truncate text-[15px] leading-snug text-foreground">{title}</span>
              {item.author && <span className="truncate text-xs text-muted-foreground">{item.author}</span>}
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
