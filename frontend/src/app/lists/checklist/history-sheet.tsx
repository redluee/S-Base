"use client";

import { useState } from "react";
import { ChevronDown } from "lucide-react";
import type { ListRun } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { CopyButton } from "@/components/motion/copy-button";
import { useCopy } from "@/components/motion/use-copy";
import { useLists } from "../lists-context";
import { formatRunDate, runAsText, snapshotScore } from "./history-model";

interface Props {
  open: boolean;
  listId: string;
  color: string;
  onClose: () => void;
}

export function HistorySheet({ open, listId, color, onClose }: Props) {
  const { index } = useLists();
  const runs = index.finishedRuns(listId);
  return (
    <BottomSheet open={open} onClose={onClose} label={t("lists.checklist.history")} centered>
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto overscroll-contain px-4 pb-5">
        <h2 className="px-1 font-display text-xl text-foreground">{t("lists.checklist.history")}</h2>
        {runs.length === 0 ? (
          <p className="px-1 py-3 text-sm text-muted-foreground">{t("lists.checklist.history.empty")}</p>
        ) : (
          <ul className="shrink-0 overflow-hidden rounded-xl bg-foreground/[0.03] ring-1 ring-foreground/[0.06]">
            {runs.map((run) => (
              <li key={run.id} className="border-t border-foreground/[0.06] first:border-t-0">
                <HistoryRun run={run} color={color} />
              </li>
            ))}
          </ul>
        )}
      </div>
    </BottomSheet>
  );
}

function HistoryRun({ run, color }: { run: ListRun; color: string }) {
  const [openRun, setOpenRun] = useState(false);
  const { state, copy } = useCopy();
  const score = snapshotScore(run.snapshot);
  const title = run.title?.trim() || t("lists.checklist.untitled");
  const text = () =>
    runAsText(run, {
      untitled: t("lists.checklist.untitled"),
      score: (done, total) => t("lists.checklist.progress", { done: String(done), total: String(total) }),
      notes: t("lists.checklist.run.note"),
    });
  return (
    <div>
      <button
        type="button"
        aria-expanded={openRun}
        onClick={() => setOpenRun((value) => !value)}
        className="flex min-h-14 w-full items-center gap-3 px-3 py-2 text-left focus-visible:outline-2 focus-visible:outline-brand"
      >
        <span className="flex min-w-0 flex-1 flex-col">
          <span className="truncate text-[15px] text-foreground">{title}</span>
          <span className="text-xs text-muted-foreground">{formatRunDate(run.finishedAt)}</span>
        </span>
        <span className="shrink-0 text-sm font-medium tabular-nums" style={{ color }}>
          {score.done}/{score.total}
        </span>
        <ChevronDown className={cn("size-4 shrink-0 text-muted-foreground transition-transform duration-200 motion-reduce:transition-none", openRun && "rotate-180")} aria-hidden="true" />
      </button>
      {openRun && (
        <div className="flex flex-col gap-3 px-3 pb-3">
          {run.note.trim() && <p className="px-1 text-sm whitespace-pre-wrap text-foreground/90">{run.note.trim()}</p>}
          {(run.snapshot ?? []).map((group, i) => (
            <div key={`${group.name ?? "loose"}-${i}`} className="flex flex-col">
              <h3 className="px-1 py-1 text-xs font-medium text-muted-foreground">{group.name ?? t("lists.checklist.loose")}</h3>
              <ul>
                {group.items.map((item, j) => (
                  <li key={j} className={cn("flex min-h-8 items-start gap-2 px-1 py-1 text-sm", item.checked ? "text-foreground" : "text-muted-foreground")}>
                    <span aria-hidden="true" className="mt-0.5 w-4 shrink-0 text-center" style={{ color: item.checked ? color : undefined }}>
                      {item.checked ? "✓" : "–"}
                    </span>
                    <span className="sr-only">{t(item.checked ? "lists.checklist.history.checked" : "lists.checklist.history.unchecked")}</span>
                    <span className={cn(!item.checked && "line-through decoration-foreground/20")}>{item.title}</span>
                  </li>
                ))}
              </ul>
            </div>
          ))}
          <div>
            <CopyButton state={state} label={t("lists.checklist.copy")} description={t("lists.checklist.copyRun")} onCopy={() => void copy(text())} />
          </div>
        </div>
      )}
    </div>
  );
}
