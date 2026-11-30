"use client";

import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { ArrowUp } from "lucide-react";
import type { TodoMove, TodoTask } from "@backend/types/todo";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { arrayMove, prefersReducedMotion } from "./block-motion";
import { EASE_OUT } from "./completion/choreography";
import { RowEnter } from "./row-enter";
import { SubtaskRow } from "./subtask-row";
import { useTodoUi } from "./todo-ui";
import { useReorder } from "./use-reorder";

interface Props {
  task: TodoTask;
  color: string;
}

const SETTLE_DELAY_MS = 420;
const SLIDE_MS = 360;

function targetSlot(ids: number[], id: number, move: TodoMove): number {
  const rest = ids.filter((other) => other !== id);
  return move.afterId !== null ? rest.indexOf(move.afterId) + 1 : Math.max(rest.indexOf(move.beforeId ?? -1), 0);
}

export function SubtaskList({ task, color }: Props) {
  const { store } = useTodoUi();
  const actions = store.actions.subtasks;
  const [adding, setAdding] = useState(false);
  const [draft, setDraft] = useState("");
  const [order, setOrder] = useState<number[] | null>(null);
  const readyRef = useRef(false);
  const addInput = useRef<HTMLTextAreaElement>(null);

  useEffect(() => {
    readyRef.current = true;
  }, []);

  const byId = new Map(task.subtasks.map((s) => [s.id, s]));
  const [settled, setSettled] = useState<Record<number, boolean>>(() =>
    Object.fromEntries(task.subtasks.map((s) => [s.id, s.done])),
  );
  const ordered = order ? order.map((id) => byId.get(id)).filter((s) => s !== undefined) : task.subtasks;
  const isSettledDone = (s: { id: number; done: boolean }) => settled[s.id] ?? false;
  const shown = [...ordered.filter((s) => !isSettledDone(s)), ...ordered.filter(isSettledDone)];
  const rowEls = useRef(new Map<number, HTMLElement>());
  const tops = useRef(new Map<number, number>());

  useEffect(() => {
    const changed = task.subtasks.filter((s) => (settled[s.id] ?? false) !== s.done);
    if (changed.length === 0) return;
    const timer = window.setTimeout(
      () => setSettled((prev) => ({ ...prev, ...Object.fromEntries(changed.map((s) => [s.id, s.done])) })),
      SETTLE_DELAY_MS,
    );
    return () => window.clearTimeout(timer);
  }, [task.subtasks, settled]);
  const done = task.subtasks.filter((s) => s.done).length;

  const reorder = useReorder(
    shown.map((s) => s.id),
    (id, move) => {
      const ids = shown.map((s) => s.id);
      setOrder(arrayMove(ids, ids.indexOf(id), targetSlot(ids, id, move)));
      void actions.move(id, move).finally(() => setOrder(null));
    },
  );

  const dragging = reorder.dragging;
  useLayoutEffect(() => {
    const next = new Map<number, number>();
    for (const [id, el] of rowEls.current) next.set(id, el.offsetTop);
    if (!dragging && !prefersReducedMotion()) {
      for (const [id, top] of next) {
        const before = tops.current.get(id);
        if (before === undefined || before === top) continue;
        rowEls.current.get(id)?.animate(
          [{ transform: `translateY(${before - top}px)` }, { transform: "translateY(0)" }],
          { duration: SLIDE_MS, easing: EASE_OUT },
        );
      }
    }
    tops.current = next;
  });

  const submit = async (keepOpen: boolean) => {
    const title = draft.replace(/\s+/g, " ").trim();
    if (!title) {
      if (!keepOpen) setAdding(false);
      return;
    }
    const afterId = task.subtasks.at(-1)?.id ?? null;
    setDraft("");
    if (keepOpen) addInput.current?.focus();
    else setAdding(false);
    await actions.create(task.id, title, afterId);
  };

  const canSave = draft.trim() !== "";

  return (
    <section aria-label={t("todo.block.subtasks")}>
      {task.subtasks.length > 0 && (
        <p className="px-1 pb-1 text-xs text-muted-foreground tabular-nums">
          {t("todo.block.subtasks")} · {done}/{task.subtasks.length}
        </p>
      )}
      <div className="flex flex-col">
        {shown.map((subtask, index) => {
          const { dragging: lifted, ref, ...props } = reorder.rowProps(subtask.id, index);
          return (
            <div
              key={subtask.id}
              {...props}
              ref={(el) => {
                ref(el);
                if (el) rowEls.current.set(subtask.id, el);
                else rowEls.current.delete(subtask.id);
              }}
              className={cn(
                "relative select-none [-webkit-touch-callout:none]",
                lifted && "z-10 rounded-lg ring-1 ring-foreground/10",
                reorder.dragging && "cursor-grabbing",
              )}
            >
              <RowEnter readyRef={readyRef} launchKey={`subtask:${subtask.id}`} skip={false} color={color}>
                <SubtaskRow
                  subtask={subtask}
                  color={color}
                  onToggle={(next) => void actions.update(subtask.id, { done: next })}
                  onTitle={(title) => void actions.update(subtask.id, { title })}
                  onRemove={() => void actions.remove(subtask.id)}
                />
              </RowEnter>
            </div>
          );
        })}
      </div>
      {adding ? (
        <div className="mt-1 flex items-center gap-1 rounded-lg bg-foreground/[0.06] focus-within:outline-2 focus-within:outline-brand motion-safe:animate-[todo-fade-up_280ms_cubic-bezier(0.23,1,0.32,1)_both]">
          <textarea
            ref={addInput}
            autoFocus
            rows={1}
            value={draft}
            maxLength={200}
            placeholder={t("todo.block.subtaskPlaceholder")}
            aria-label={t("todo.block.subtaskPlaceholder")}
            onChange={(e) => setDraft(e.target.value.replace(/\n/g, " "))}
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                void submit(true);
              } else if (e.key === "Escape" && !draft) {
                e.stopPropagation();
                setAdding(false);
              }
            }}
            onBlur={() => {
              if (draft.trim()) void submit(false);
              else setAdding(false);
            }}
            className="min-h-11 min-w-0 flex-1 resize-none bg-transparent px-3 py-2.5 text-sm leading-6 text-pretty text-foreground outline-none field-sizing-content placeholder:text-muted-foreground"
          />
          <button
            type="button"
            disabled={!canSave}
            aria-label={t("todo.block.subtaskSave")}
            onPointerDown={(e) => e.preventDefault()}
            onClick={() => void submit(true)}
            className={cn(
              "flex size-11 shrink-0 items-center justify-center rounded-lg transition-colors duration-150 focus-visible:outline-2 focus-visible:outline-brand",
              canSave ? "text-brand hover:bg-brand/10" : "text-muted-foreground/40",
            )}
          >
            <ArrowUp className="size-5" strokeWidth={2.5} aria-hidden="true" />
          </button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => setAdding(true)}
          className="mt-1 flex min-h-11 w-full items-center rounded-lg px-1 text-left text-sm text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
        >
          {t("todo.block.addSubtask")}
        </button>
      )}
    </section>
  );
}
