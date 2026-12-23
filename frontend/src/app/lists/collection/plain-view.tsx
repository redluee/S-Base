"use client";

import { useState } from "react";
import { ChevronDown, Plus } from "lucide-react";
import type { ListItem, SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { originFrom } from "@/components/motion/sheet-morph";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { ItemRow } from "../shared/item-row";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { displayTitle } from "../shared/parsers";
import { ReorderList } from "../shared/reorder-list";
import { focusQuickAdd } from "../shared/quick-add";
import { EmptyNote } from "./empty-note";

const addButton =
  "flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand";

export function PlainView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const [showDone, setShowDone] = useState(false);
  const groups = index.groupsOf(list.id);
  const all = index.itemsOf(list.id);
  const done = all.filter((item) => item.status === "done");
  const sections = [{ id: null as string | null, name: null as string | null }, ...groups.map((g) => ({ id: g.id as string | null, name: g.name as string | null }))];
  const openCount = all.length - done.length;

  const row = (item: ListItem, checked: boolean) => {
    const title = displayTitle(item);
    return (
      <ItemRow
        title={title}
        color={color}
        checked={checked}
        mode={checked ? "toggle" : "collapse"}
        onOpen={(origin) => ui.openItem(item.id, origin)}
        onComplete={() => (checked ? actions.reopen(item.id) : actions.complete(item.id))}
        onDelete={() => actions.remove("items", item.id)}
      >
        <span className={cn("truncate text-[15px] leading-snug", checked && "line-through decoration-muted-foreground/50")}>{title}</span>
        {item.note && <span className="truncate text-xs text-muted-foreground">{item.note.split("\n")[0]}</span>}
      </ItemRow>
    );
  };

  return (
    <>
      <PageHeader list={list} subtitle={t("lists.collection.plain.count", { open: String(openCount), done: String(done.length) })} />
      <div className="mt-5 flex flex-col gap-5">
        {all.length === 0 && (
          <div className={surface}>
            <EmptyNote text={t("lists.collection.plain.empty")} />
          </div>
        )}
        {sections.map((section) => {
          const open = index.itemsOf(list.id, section.id).filter((item) => item.status !== "done");
          if (section.id === null && open.length === 0) return null;
          return (
            <section key={section.id ?? "none"} aria-label={section.name ?? t("lists.collection.plain.ungrouped")}>
              {section.name && (
                <div className="mb-1 flex items-center justify-between pl-1">
                  <h2 className="truncate text-xs font-medium tracking-wide text-muted-foreground uppercase">{section.name}</h2>
                  <button
                    type="button"
                    className={cn(addButton, "-my-2")}
                    aria-label={t("lists.collection.plain.addTo", { name: section.name })}
                    onClick={(e) => {
                      focusQuickAdd();
                      ui.openQuickAdd({ listId: list.id, groupId: section.id }, originFrom(e.currentTarget));
                    }}
                  >
                    <Plus className="size-4" aria-hidden="true" />
                  </button>
                </div>
              )}
              <div className={cn("overflow-hidden", surface)}>
                {open.length === 0 ? (
                  <p className="px-4 py-3 text-sm text-muted-foreground">{t("lists.collection.plain.emptyGroup")}</p>
                ) : (
                  <ReorderList
                    rows={open}
                    label={section.name ?? list.name}
                    rowClassName="border-b border-foreground/[0.06] last:border-b-0"
                    onMove={(id, move) => actions.move("items", id, move)}
                    render={(item) => row(item, false)}
                  />
                )}
              </div>
            </section>
          );
        })}
        {done.length > 0 && (
          <section>
            <button
              type="button"
              aria-expanded={showDone}
              onClick={() => setShowDone((v) => !v)}
              className="flex min-h-11 items-center gap-2 rounded-lg pl-1 text-xs font-medium tracking-wide text-muted-foreground uppercase focus-visible:outline-2 focus-visible:outline-brand"
            >
              <ChevronDown className={cn("size-4 transition-transform duration-200 motion-reduce:transition-none", !showDone && "-rotate-90")} aria-hidden="true" />
              {t("lists.collection.plain.done", { count: String(done.length) })}
            </button>
            {showDone && (
              <div className={cn("mt-1 overflow-hidden divide-y divide-foreground/[0.06]", surface)}>
                {done.map((item) => (
                  <div key={item.id}>{row(item, true)}</div>
                ))}
              </div>
            )}
          </section>
        )}
      </div>
      <FabBar>
        <AddFab list={list} />
      </FabBar>
    </>
  );
}
