"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Check, ChevronDown, History, Pencil } from "lucide-react";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { haptic } from "@/components/motion/haptics";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { useLists } from "../lists-context";
import { useBurst } from "../shared/completion";
import { AddFab } from "../shared/add-fab";
import { FabBar } from "../shared/fab-bar";
import { iconButton, listColor, surface } from "../shared/list-theme";
import { PageHeader } from "../shared/page-header";
import {
  buildChecklist,
  completionEvents,
  completionState,
  UNGROUPED_ID,
  type CompletionState,
  type SectionModel,
} from "./checklist-model";
import { HistorySheet } from "./history-sheet";
import { RunSheet } from "./run-sheet";
import { RunSummary } from "./run-summary";
import { SectionBlock } from "./section-block";
import { playSectionWave } from "./section-wave";
import { useNow } from "./use-now";

type Sheet = "run" | "history" | null;

export function ChecklistView({ list }: { list: SList }) {
  const { index } = useLists();
  const burst = useBurst();
  const now = useNow();
  const color = listColor(list);
  const [edit, setEdit] = useState(false);
  const [sheet, setSheet] = useState<Sheet>(null);
  const [laterOpen, setLaterOpen] = useState(false);
  const run = index.openRun(list.id);
  const groups = index.groupsOf(list.id);
  const items = index.itemsOf(list.id);

  const model = useMemo(
    () => buildChecklist({ groups, items, checks: run?.checks ?? [], now, showEmpty: edit }),
    [groups, items, run, now, edit],
  );
  const sections: SectionModel[] = edit
    ? [...model.due, ...model.later].sort((a, b) => (a.group?.position ?? -Infinity) - (b.group?.position ?? -Infinity))
    : model.due;

  const waves = useRef(new Map<string, HTMLSpanElement | null>());
  const summary = useRef<HTMLDivElement>(null);
  const cards = useRef<HTMLDivElement>(null);
  const prev = useRef<CompletionState | null>(null);
  const state = useMemo(() => completionState(model), [model]);
  useEffect(() => {
    const events = completionEvents(prev.current, state);
    prev.current = state;
    for (const id of events.sections) if (!events.all) playSectionWave(waves.current.get(id) ?? null);
    if (!events.all) return;
    haptic("pop");
    if (prefersReducedMotion()) return;
    const rects = [summary.current, ...(cards.current?.querySelectorAll("section") ?? [])].flatMap((el) =>
      el ? [el.getBoundingClientRect()] : [],
    );
    for (const rect of rects) burst(rect, color);
  }, [state, burst, color]);

  const titled = groups.length > 0 || model.later.length > 0;
  const hasAny = items.length > 0;
  const toggleEdit = (
    <button
      type="button"
      className={cn(iconButton, edit && "text-brand")}
      aria-pressed={edit}
      aria-label={t(edit ? "lists.checklist.editDone" : "lists.checklist.edit")}
      title={t(edit ? "lists.checklist.editDone" : "lists.checklist.edit")}
      onClick={() => setEdit((value) => !value)}
    >
      {edit ? <Check className="size-5" aria-hidden="true" /> : <Pencil className="size-[18px]" aria-hidden="true" />}
    </button>
  );
  const historyButton = (
    <button type="button" className={iconButton} aria-label={t("lists.checklist.history")} title={t("lists.checklist.history")} onClick={() => setSheet("history")}>
      <History className="size-5" aria-hidden="true" />
    </button>
  );

  return (
    <>
      <PageHeader list={list} actions={<>{historyButton}{toggleEdit}</>} />
      <div ref={cards} className="mt-4 flex flex-col gap-3">
        {!edit && hasAny && <RunSummary ref={summary} progress={model.progress} run={run} color={color} onOpenRun={() => setSheet("run")} />}
        {edit && <p className="px-1 text-sm text-pretty text-muted-foreground">{t("lists.checklist.editHint")}</p>}
        {!hasAny && !edit && (
          <p className={cn("p-6 text-center text-sm text-muted-foreground", surface)}>{t("lists.checklist.empty")}</p>
        )}
        {sections.map((section) => (
          <SectionBlock
            key={section.id}
            ref={(el) => void waves.current.set(section.id, el)}
            section={section}
            list={list}
            color={color}
            edit={edit}
            titled={titled && (section.id !== UNGROUPED_ID || sections.length > 1)}
          />
        ))}
        {!edit && model.later.length > 0 && (
          <div className="flex flex-col gap-3">
            <button
              type="button"
              aria-expanded={laterOpen}
              onClick={() => setLaterOpen((value) => !value)}
              className="flex min-h-11 items-center gap-2 rounded-xl px-2 text-sm text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
            >
              <ChevronDown className={cn("size-4 transition-transform duration-200 motion-reduce:transition-none", !laterOpen && "-rotate-90")} aria-hidden="true" />
              {t("lists.checklist.later")}
              <span className="tabular-nums text-muted-foreground/70 light:text-muted-foreground">{model.later.reduce((n, s) => n + s.total, 0)}</span>
            </button>
            {laterOpen &&
              model.later.map((section) => (
                <SectionBlock key={section.id} section={section} list={list} color={color} edit={false} titled />
              ))}
          </div>
        )}
      </div>
      <RunSheet open={sheet === "run"} list={list} run={run} color={color} onClose={() => setSheet(null)} />
      <HistorySheet open={sheet === "history"} listId={list.id} color={color} onClose={() => setSheet(null)} />
      <FabBar>
        <AddFab list={list} />
      </FabBar>
    </>
  );
}
