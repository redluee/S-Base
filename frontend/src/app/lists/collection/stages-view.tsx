"use client";

import { useState } from "react";
import { ArrowRight, RotateCcw } from "lucide-react";
import { ITEM_STATUSES, type ItemStatus } from "@backend/shared/lists";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { ItemRow } from "../shared/item-row";
import { listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import { displayTitle, parseQuoteInput } from "../shared/parsers";
import { ReorderList } from "../shared/reorder-list";
import { nextStage, pageOf, stageCounts } from "./collection-logic";
import { EmptyNote } from "./empty-note";

const move =
  "flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand";

export function StagesView({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const color = listColor(list);
  const [stage, setStage] = useState<ItemStatus>("open");
  const all = index.itemsOf(list.id);
  const counts = stageCounts(all);
  const items = all.filter((item) => item.status === stage);
  const target = nextStage(stage);

  return (
    <>
      <PageHeader list={list} />
      <div role="tablist" aria-label={t("lists.collection.stages.label")} className="mt-4 grid grid-cols-3 gap-1 rounded-xl bg-foreground/[0.04] p-1">
        {ITEM_STATUSES.map((status) => {
          const active = status === stage;
          return (
            <button
              key={status}
              type="button"
              role="tab"
              id={`stage-tab-${status}`}
              aria-selected={active}
              aria-controls="stage-panel"
              tabIndex={active ? 0 : -1}
              onClick={() => setStage(status)}
              onKeyDown={(e) => {
                const step = e.key === "ArrowRight" ? 1 : e.key === "ArrowLeft" ? -1 : 0;
                if (!step) return;
                const next = ITEM_STATUSES[(ITEM_STATUSES.indexOf(status) + step + 3) % 3];
                setStage(next);
                document.getElementById(`stage-tab-${next}`)?.focus();
              }}
              className={cn(
                "flex min-h-11 items-center justify-center gap-2 rounded-lg text-sm font-medium transition-[background-color,color,scale] duration-150 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-brand motion-reduce:transition-none",
                active ? "bg-foreground/[0.12] text-foreground ring-1 ring-foreground/15" : "text-muted-foreground hover:text-foreground",
              )}
            >
              {t(`lists.status.${status}`)}
              <span className="text-xs tabular-nums opacity-60 light:opacity-100">{counts[status]}</span>
            </button>
          );
        })}
      </div>
      <div id="stage-panel" role="tabpanel" aria-labelledby={`stage-tab-${stage}`} className={cn("mt-4 overflow-hidden", surface)}>
        {items.length === 0 ? (
          <EmptyNote text={t(all.length === 0 ? "lists.collection.stages.emptyAll" : `lists.collection.stages.empty.${stage}`)} />
        ) : (
          <ReorderList
            key={stage}
            rows={items}
            label={t(`lists.status.${stage}`)}
            rowClassName="border-b border-foreground/[0.06] last:border-b-0"
            onMove={(id, m) => actions.move("items", id, m)}
            render={(item) => {
              const title = displayTitle(item);
              const page = pageOf(item);
              const details = [item.author, page !== null && t("lists.collection.stages.page", { page: String(page) })].filter(Boolean).join(" · ");
              const label = t("lists.collection.stages.moveTo", { title, stage: t(`lists.status.${target}`) });
              return (
                <ItemRow
                  title={title}
                  color={color}
                  checkable={false}
                  leading={<span className="w-5 shrink-0" aria-hidden="true" />}
                  checked={stage === "done"}
                  onOpen={(origin) => ui.openItem(item.id, origin)}
                  onComplete={() => actions.setStatus(item.id, target)}
                  onDelete={() => actions.remove("items", item.id)}
                  trailing={
                    <button type="button" className={move} aria-label={label} title={label} onClick={() => actions.setStatus(item.id, target)}>
                      {stage === "done" ? <RotateCcw className="size-4" aria-hidden="true" /> : <ArrowRight className="size-4" aria-hidden="true" />}
                    </button>
                  }
                >
                  <span className={cn("truncate text-[15px] leading-snug", stage === "done" && "text-muted-foreground")}>{title}</span>
                  {details && <span className="truncate text-xs text-muted-foreground">{details}</span>}
                </ItemRow>
              );
            }}
          />
        )}
      </div>
      <FabBar>
        <AddFab list={list} request={{ status: stage, parse: parseQuoteInput }} />
      </FabBar>
    </>
  );
}
