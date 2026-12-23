"use client";

import { useEffect, useRef, useState } from "react";
import { LIST_NOTE_MAX, normalizeLine } from "@backend/shared/lists";
import type { ListRun, SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { createDebouncedSaver } from "@/components/motion/block-motion";
import { useLists } from "../lists-context";
import { pillButton } from "../shared/list-theme";

interface Props {
  open: boolean;
  list: SList;
  run: ListRun | undefined;
  color: string;
  onClose: () => void;
}

const field =
  "w-full rounded-xl bg-foreground/[0.06] px-3 text-base text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand";

export function RunSheet({ open, list, run, color, onClose }: Props) {
  return (
    <BottomSheet open={open} onClose={onClose} label={t(run ? "lists.checklist.run.title" : "lists.checklist.run.new")} centered>
      {open && <Body key={run?.id ?? "new"} list={list} run={run} color={color} onClose={onClose} />}
    </BottomSheet>
  );
}

function Body({ list, run, color, onClose }: Omit<Props, "open">) {
  const { actions } = useLists();
  const [title, setTitle] = useState(run?.title ?? "");
  const [note, setNote] = useState(run?.note ?? "");
  const runId = run?.id;
  const saver = useRef<ReturnType<typeof createDebouncedSaver<{ title: string; note: string }>> | null>(null);

  useEffect(() => {
    if (!runId) return;
    const instance = createDebouncedSaver<{ title: string; note: string }>((value) => {
      actions.patch("runs", runId, { title: normalizeLine(value.title) || null, note: value.note });
    }, 400);
    saver.current = instance;
    return () => {
      instance.flush();
      saver.current = null;
    };
  }, [runId, actions]);

  const update = (next: { title: string; note: string }) => {
    setTitle(next.title);
    setNote(next.note);
    saver.current?.schedule(next);
  };
  const clean = normalizeLine(title) || null;
  const act = (action: () => void) => {
    saver.current?.flush();
    action();
    onClose();
  };

  return (
    <div className="flex min-h-0 flex-col gap-3 overflow-y-auto overscroll-contain px-4 pb-5">
      <h2 className="px-1 font-display text-xl text-foreground">{t(run ? "lists.checklist.run.title" : "lists.checklist.run.new")}</h2>
      <label className="flex flex-col gap-1.5">
        <span className="px-1 text-xs text-muted-foreground">{t("lists.checklist.run.name")}</span>
        <input
          value={title}
          maxLength={120}
          autoComplete="off"
          placeholder={t("lists.checklist.run.namePlaceholder")}
          onChange={(e) => update({ title: e.target.value, note })}
          onKeyDown={(e) => e.key === "Enter" && !run && act(() => actions.startRun(list.id, clean))}
          className={`${field} min-h-12`}
        />
      </label>
      {run && (
        <label className="flex flex-col gap-1.5">
          <span className="px-1 text-xs text-muted-foreground">{t("lists.checklist.run.note")}</span>
          <textarea
            value={note}
            maxLength={LIST_NOTE_MAX}
            rows={4}
            placeholder={t("lists.checklist.run.notePlaceholder")}
            onChange={(e) => update({ title, note: e.target.value })}
            className={`${field} min-h-24 resize-y py-3 text-sm leading-relaxed`}
          />
        </label>
      )}
      <div className="flex flex-wrap gap-2 pt-1">
        {run ? (
          <>
            <button type="button" className={`${pillButton} font-medium text-zinc-950`} style={{ backgroundColor: color }} onClick={() => act(() => actions.finishRun(run.id))}>
              {t("lists.checklist.finish")}
            </button>
            <button type="button" className={pillButton} onClick={() => act(() => actions.newRun(list.id))}>
              {t("lists.checklist.newRun")}
            </button>
          </>
        ) : (
          <button type="button" className={`${pillButton} font-medium text-zinc-950`} style={{ backgroundColor: color }} onClick={() => act(() => actions.startRun(list.id, clean))}>
            {t("lists.checklist.start")}
          </button>
        )}
      </div>
    </div>
  );
}
