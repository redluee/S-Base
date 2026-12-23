"use client";

import { useEffect, useRef, useState } from "react";
import { Check } from "lucide-react";
import type { TodoSubtask } from "@backend/types/todo";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CopyButton, headerButton } from "@/components/motion/copy-button";
import { selectRange, subtasksToText, toggleSelected } from "./subtask-selection";
import { useCopy } from "@/components/motion/use-copy";

interface Props {
  subtasks: TodoSubtask[];
  onClose: () => void;
}

export function SubtaskSelect({ subtasks, onClose }: Props) {
  const [selected, setSelected] = useState<Set<number>>(() => new Set());
  const anchor = useRef<number | null>(null);
  const { state, copy } = useCopy(onClose);
  const ids = subtasks.map((s) => s.id);
  const chosen = subtasks.filter((s) => selected.has(s.id));
  const allSelected = chosen.length === subtasks.length;
  const copyChosen = () => void copy(subtasksToText(chosen));

  const keys = useRef({ copyChosen, onClose });
  useEffect(() => {
    keys.current = { copyChosen, onClose };
  });

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        e.stopImmediatePropagation();
        keys.current.onClose();
      } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "c" && !window.getSelection()?.toString()) {
        e.preventDefault();
        keys.current.copyChosen();
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => window.removeEventListener("keydown", onKey, true);
  }, []);

  return (
    <section aria-label={t("todo.copy.selectSubtasks")} className="select-none">
      <div className="flex min-h-11 items-center">
        <p className="min-w-0 flex-1 px-1 text-xs text-foreground tabular-nums" aria-live="polite">
          {t("todo.copy.selectedCount", { count: String(chosen.length) })}
        </p>
        <button
          type="button"
          onClick={() => setSelected(allSelected ? new Set() : new Set(ids))}
          className={headerButton}
        >
          {allSelected ? t("todo.copy.selectNone") : t("todo.copy.selectAll")}
        </button>
        <CopyButton
          state={state}
          label={t("todo.copy.copy")}
          description={t("todo.copy.copySelected")}
          disabled={chosen.length === 0}
          onCopy={copyChosen}
        />
        <button type="button" onClick={onClose} className={headerButton}>
          {t("todo.copy.cancel")}
        </button>
      </div>
      <div className="flex flex-col">
        {subtasks.map((subtask) => {
          const checked = selected.has(subtask.id);
          return (
            <button
              key={subtask.id}
              type="button"
              role="checkbox"
              aria-checked={checked}
              onMouseDown={(e) => {
                if (e.shiftKey) e.preventDefault();
              }}
              onClick={(e) => {
                setSelected(
                  e.shiftKey ? selectRange(ids, selected, anchor.current, subtask.id) : toggleSelected(selected, subtask.id),
                );
                anchor.current = subtask.id;
              }}
              className={cn(
                "flex min-h-11 w-full items-start gap-1 rounded-lg pr-3 text-left transition-colors focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand",
                checked ? "bg-foreground/[0.08]" : "hover:bg-foreground/[0.04]",
              )}
            >
              <span className="flex size-11 shrink-0 items-center justify-center" aria-hidden="true">
                <span
                  className={cn(
                    "flex size-5 items-center justify-center rounded-md border transition-colors",
                    checked ? "border-brand bg-brand text-black" : "border-muted-foreground/60",
                  )}
                >
                  {checked && <Check className="size-3.5" strokeWidth={3} />}
                </span>
              </span>
              <span
                className={cn(
                  "min-w-0 flex-1 py-2.5 text-sm leading-6 break-words text-pretty",
                  subtask.done && "text-muted-foreground line-through",
                )}
              >
                {subtask.title}
              </span>
            </button>
          );
        })}
      </div>
      <p className="mt-1 flex min-h-11 items-center px-1 text-sm text-muted-foreground">{t("todo.copy.hint")}</p>
    </section>
  );
}
