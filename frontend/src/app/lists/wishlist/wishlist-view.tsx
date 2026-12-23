"use client";

import { useState } from "react";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { ReorderList } from "../shared/reorder-list";
import { DoneSection } from "./done-section";
import { WishRow } from "./wish-row";
import { WishlistTabs } from "./wishlist-tabs";
import { WishlistTotal } from "./wishlist-total";
import { effectiveFilter, FILTER_ALL, FILTER_NONE, splitWishes, totalOf } from "./wishlist-state";

export function WishlistView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const items = index.itemsOf(list.id);
  const groups = index.groupsOf(list.id);
  const [chosen, setFilter] = useState(FILTER_ALL);
  const filter = effectiveFilter(chosen, groups);
  const { open, done } = splitWishes(items, filter);
  const showPerson = filter === FILTER_ALL && groups.length > 0;
  const groupId = filter === FILTER_ALL || filter === FILTER_NONE ? undefined : filter;
  const empty = items.length === 0 ? t("lists.view.empty") : t("lists.wishlist.emptyFilter");

  return (
    <>
      <PageHeader list={list} />
      <WishlistTotal total={totalOf(open)} count={open.length} />
      <WishlistTabs groups={groups} items={items} filter={filter} onFilter={setFilter} onManage={() => ui.openGroups(list.id)} />
      {open.length === 0 && done.length === 0 && (
        <p className={`mt-2 p-6 text-center text-sm text-muted-foreground ${surface}`}>{empty}</p>
      )}
      {open.length > 0 && (
        <ReorderList
          rows={open}
          label={t("lists.wishlist.openLabel")}
          className={`mt-2 divide-y divide-foreground/[0.06] overflow-hidden ${surface}`}
          onMove={(id, move) => actions.move("items", id, move)}
          render={(item) => (
            <WishRow item={item} color={color} group={groups.find((g) => g.id === item.groupId)} showPerson={showPerson} />
          )}
        />
      )}
      <DoneSection items={done} groups={groups} color={color} showPerson={showPerson} />
      <FabBar>
        <AddFab list={list} request={groupId ? { groupId } : undefined} />
      </FabBar>
    </>
  );
}
