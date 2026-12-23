"use client";

import { Check, ChevronRight, Copy } from "lucide-react";
import type { ListItem, SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useCopy } from "@/components/motion/use-copy";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { ItemRow } from "../shared/item-row";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { displayTitle, domainOf } from "../shared/parsers";
import { ReorderList } from "../shared/reorder-list";
import { openExternal } from "./collection-logic";
import { EmptyNote } from "./empty-note";

const small =
  "flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand";

function CopyLink({ url, title }: { url: string; title: string }) {
  const { state, copy } = useCopy();
  const Icon = state === "copied" ? Check : Copy;
  const label = t("lists.collection.links.copy", { title });
  return (
    <button type="button" className={cn(small, state === "copied" && "text-brand hover:text-brand")} aria-label={label} title={label} onClick={() => void copy(url)}>
      <Icon className="size-4" aria-hidden="true" />
      <span className="sr-only" aria-live="polite">
        {state === "copied" ? t("common.copy.copied") : state === "failed" ? t("common.copy.failed") : ""}
      </span>
    </button>
  );
}

export function LinksView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const items = index.itemsOf(list.id);

  const body = (item: ListItem) => {
    const title = displayTitle(item);
    const domain = domainOf(item.url);
    return (
      <ItemRow
        title={title}
        color={color}
        checkable={false}
        leading={<span className="w-5 shrink-0" aria-hidden="true" />}
        onOpen={(origin) => (item.url ? openExternal(item.url) : ui.openItem(item.id, origin))}
        onDelete={() => actions.remove("items", item.id)}
        trailing={
          <>
            {item.url && <CopyLink url={item.url} title={title} />}
            <button
              type="button"
              className={small}
              aria-label={t("lists.collection.links.details", { title })}
              title={t("lists.collection.links.details", { title })}
              onClick={(e) => ui.openItem(item.id, e.currentTarget.closest("li")?.getBoundingClientRect() ?? e.currentTarget.getBoundingClientRect())}
            >
              <ChevronRight className="size-5" aria-hidden="true" />
            </button>
          </>
        }
      >
        <span className="truncate text-[15px] leading-snug">{title}</span>
        <span className="truncate text-xs text-muted-foreground">{domain ?? t("lists.collection.links.noLink")}</span>
      </ItemRow>
    );
  };

  return (
    <>
      <PageHeader list={list} />
      <div className={cn("mt-5 overflow-hidden", surface)}>
        {items.length === 0 ? (
          <EmptyNote text={t("lists.collection.links.empty")} />
        ) : (
          <ReorderList
            rows={items}
            label={list.name}
            rowClassName="border-b border-foreground/[0.06] last:border-b-0"
            onMove={(id, m) => actions.move("items", id, m)}
            render={body}
          />
        )}
      </div>
      <FabBar>
        <AddFab list={list} />
      </FabBar>
    </>
  );
}
