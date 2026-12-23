"use client";

import { useState } from "react";
import { Pencil, Trash2 } from "lucide-react";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Chip, ChipCount } from "@/components/motion/chip";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { ReorderList } from "../shared/reorder-list";
import { authorsOf, byAuthor } from "./collection-logic";
import { EmptyNote } from "./empty-note";
import { QuoteReader } from "./quote-reader";

const tool =
  "flex size-11 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand";

export function QuotesView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const [author, setAuthor] = useState<string | null>(null);
  const [reading, setReading] = useState<string | null>(null);
  const all = index.itemsOf(list.id);
  const authors = authorsOf(all);
  const activeAuthor = author !== null && authors.some((a) => a.key === author) ? author : null;
  const items = byAuthor(all, activeAuthor);

  return (
    <>
      <PageHeader list={list} subtitle={all.length > 0 ? t("lists.collection.quotes.count", { count: String(all.length) }) : undefined} />
      {authors.length > 1 && (
        <div role="group" aria-label={t("lists.collection.quotes.authors")} className="-mx-4 mt-4 flex gap-1.5 overflow-x-auto px-4 pb-1 [scrollbar-width:none]">
          <Chip active={activeAuthor === null} onClick={() => setAuthor(null)}>
            {t("lists.collection.quotes.all")}
            <ChipCount value={all.length} active={activeAuthor === null} />
          </Chip>
          {authors.map((a) => (
            <Chip key={a.key} active={activeAuthor === a.key} onClick={() => setAuthor(a.key)}>
              {a.name}
              <ChipCount value={a.count} active={activeAuthor === a.key} />
            </Chip>
          ))}
        </div>
      )}
      <div className="mt-4">
        {items.length === 0 ? (
          <div className={surface}>
            <EmptyNote text={t("lists.collection.quotes.empty")} />
          </div>
        ) : (
          <ReorderList
            rows={items}
            label={list.name}
            className="gap-3"
            onMove={(id, m) => actions.move("items", id, m)}
            render={(item) => (
              <article className={cn("group/quote relative flex items-stretch", surface)}>
                <button
                  type="button"
                  aria-label={t("lists.collection.quotes.read", { title: item.title })}
                  onClick={() => setReading(item.id)}
                  className="flex min-h-11 min-w-0 flex-1 flex-col gap-3 rounded-2xl p-5 pr-2 text-left focus-visible:outline-2 focus-visible:outline-brand"
                >
                  <span aria-hidden="true" className="font-serif text-4xl leading-none" style={{ color }}>
                    {"\u201C"}
                  </span>
                  <blockquote className="-mt-4 font-serif text-lg leading-relaxed text-pretty text-foreground">{item.title}</blockquote>
                  {item.author && <span className="text-xs text-muted-foreground">{item.author}</span>}
                </button>
                <div className="flex flex-col justify-start py-1 pr-1">
                  <button
                    type="button"
                    className={tool}
                    aria-label={t("lists.collection.quotes.edit", { title: item.title })}
                    onClick={(e) => ui.openItem(item.id, e.currentTarget.closest("article")?.getBoundingClientRect() ?? null)}
                  >
                    <Pencil className="size-4" aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    className={cn(tool, "hover:text-red-400")}
                    aria-label={t("lists.row.delete", { title: item.title })}
                    onClick={() => actions.remove("items", item.id)}
                  >
                    <Trash2 className="size-4" aria-hidden="true" />
                  </button>
                </div>
              </article>
            )}
          />
        )}
      </div>
      <FabBar>
        <AddFab list={list} />
      </FabBar>
      {reading && (
        <QuoteReader
          quotes={items}
          startId={reading}
          color={color}
          onClose={() => setReading(null)}
          onEdit={(id) => {
            setReading(null);
            ui.openItem(id, null);
          }}
        />
      )}
    </>
  );
}
