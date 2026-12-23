"use client";

import { useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { Check, Trash2 } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { haptic } from "@/components/motion/haptics";
import {
  completionSteps,
  deletionDuration,
  FILL_MS,
  stepsEnd,
  type CompletionPhase,
} from "@/components/motion/choreography";
import {
  collapse,
  paintSwipe,
  type RowParts,
  springBack,
  squash,
  sweepWave,
  swipeOut,
} from "@/components/motion/row-animations";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { useRowSwipe } from "@/components/motion/use-row-swipe";
import { TaskCheck } from "@/app/todo/task-check";
import { listSettled, useBurst } from "./completion";

export interface ItemRowProps {
  title: string;
  color: string;
  children: ReactNode;
  onOpen?: (origin: DOMRect) => void;
  onComplete?: () => void;
  onDelete?: () => void;
  mode?: "collapse" | "toggle";
  checked?: boolean;
  checkable?: boolean;
  leading?: ReactNode;
  trailing?: ReactNode;
  className?: string;
}

const CHECK = "group flex size-11 shrink-0 items-center justify-center rounded-full focus-visible:outline-2 focus-visible:outline-brand";

export function ItemRow({
  title,
  color,
  children,
  onOpen,
  onComplete,
  onDelete,
  mode = "collapse",
  checked = false,
  checkable = true,
  leading,
  trailing,
  className,
}: ItemRowProps) {
  const burst = useBurst();
  const [phase, setPhase] = useState<CompletionPhase>("idle");
  const [late] = useState(() => listSettled());
  const busy = useRef(false);
  const timers = useRef<number[]>([]);
  const commit = useRef<(() => void) | null>(null);
  const outerRef = useRef<HTMLDivElement>(null);
  const innerRef = useRef<HTMLDivElement>(null);
  const waveRef = useRef<HTMLSpanElement>(null);
  const tintRef = useRef<HTMLSpanElement>(null);
  const completeStrip = useRef<HTMLDivElement>(null);
  const deleteStrip = useRef<HTMLDivElement>(null);
  const handlers = useRef({ onComplete, onDelete });

  useEffect(() => {
    handlers.current = { onComplete, onDelete };
  });

  useEffect(() => {
    const scheduled = timers.current;
    return () => {
      for (const id of scheduled) window.clearTimeout(id);
      commit.current?.();
      commit.current = null;
    };
  }, []);

  const parts = useCallback(
    (): RowParts => ({
      outer: outerRef.current,
      inner: innerRef.current,
      wave: waveRef.current,
      tint: tintRef.current,
      completeStrip: completeStrip.current,
      deleteStrip: deleteStrip.current,
    }),
    [],
  );

  const after = (ms: number, fn: () => void) => void timers.current.push(window.setTimeout(fn, ms));
  const settle = (ms: number, work: () => void) => {
    commit.current = () => {
      commit.current = null;
      work();
    };
    after(ms, () => commit.current?.());
  };

  const runComplete = (swipeOffset = 0) => {
    if (busy.current || !handlers.current.onComplete) return;
    haptic("pop");
    if (swipeOffset) springBack(parts(), swipeOffset);
    if (mode === "toggle") {
      handlers.current.onComplete();
      return;
    }
    busy.current = true;
    const reduced = prefersReducedMotion();
    const steps = completionSteps();
    const lead = swipeOffset ? FILL_MS : 0;
    settle(lead + stepsEnd(steps), () => handlers.current.onComplete?.());
    for (const step of steps) {
      after(lead + step.at, () => {
        setPhase(step.phase);
        const current = parts();
        if (step.phase === "waving") sweepWave(current.wave, reduced);
        if (step.phase === "squashing") squash(current.inner);
        if (step.phase === "dusting") {
          const rect = current.outer?.getBoundingClientRect();
          if (rect && !reduced) burst(rect, color);
          collapse(current, step.duration);
        }
      });
    }
  };

  const runDelete = (offset = 0) => {
    if (busy.current || !handlers.current.onDelete) return;
    busy.current = true;
    swipeOut(parts(), offset);
    settle(deletionDuration(), () => handlers.current.onDelete?.());
  };

  const swipe = useRowSwipe({
    enabled: () => !busy.current,
    rowWidth: () => outerRef.current?.offsetWidth ?? 0,
    paint: (offset, visual) => {
      const allowed = offset > 0 ? handlers.current.onComplete : handlers.current.onDelete;
      if (allowed) paintSwipe(parts(), offset, visual, color);
    },
    onRelease: (action, offset) => {
      if (action === "complete" && handlers.current.onComplete) runComplete(offset);
      else if (action === "delete" && handlers.current.onDelete) runDelete(offset);
      else springBack(parts(), offset);
    },
  });

  const active = phase !== "idle";
  return (
    <div
      ref={outerRef}
      className={cn(
        "relative touch-pan-y overflow-hidden",
        late && "motion-safe:animate-[todo-fade-up_280ms_cubic-bezier(0.23,1,0.32,1)_both]",
        className,
      )}
      {...swipe}
    >
      <div
        ref={completeStrip}
        aria-hidden="true"
        className="absolute inset-y-0 left-0 flex w-0 items-center justify-start overflow-hidden pl-4 text-zinc-950 opacity-0"
        style={{ backgroundColor: color }}
      >
        <span className="flex size-6 shrink-0 items-center justify-center">
          <Check className="size-5" strokeWidth={3} />
        </span>
      </div>
      <div
        ref={deleteStrip}
        aria-hidden="true"
        className="absolute inset-y-0 right-0 flex w-0 items-center justify-end overflow-hidden bg-destructive pr-4 text-white opacity-0"
      >
        <span className="flex size-6 shrink-0 items-center justify-center">
          <Trash2 className="size-5" />
        </span>
      </div>
      <div ref={innerRef} className="group/row relative flex min-h-14 origin-center items-center bg-card pr-1 pl-1">
        {checkable && onComplete && (
          <button
            type="button"
            className={CHECK}
            aria-label={t(checked ? "lists.row.uncheck" : "lists.row.complete", { title })}
            aria-pressed={mode === "toggle" ? checked : undefined}
            onClick={() => runComplete()}
          >
            <TaskCheck color={color} checked={checked || active} />
          </button>
        )}
        {leading}
        <button
          type="button"
          className={cn(
            "flex min-h-14 min-w-0 flex-1 items-center gap-3 rounded-lg py-2 pr-3 pl-1 text-left focus-visible:outline-2 focus-visible:outline-brand",
            !onOpen && "cursor-default",
          )}
          aria-label={t("lists.row.open", { title })}
          onClick={(e) => onOpen?.(outerRef.current?.getBoundingClientRect() ?? e.currentTarget.getBoundingClientRect())}
          onKeyDown={(e) => {
            if (e.key !== "Delete" || !onDelete) return;
            e.preventDefault();
            runDelete();
          }}
        >
          <span className={cn("flex min-w-0 flex-1 flex-col gap-0.5", (active || (checked && mode === "collapse")) && "text-muted-foreground")}>
            {children}
          </span>
        </button>
        {trailing}
        {onDelete && (
          <button
            type="button"
            aria-label={t("lists.row.delete", { title })}
            title={t("lists.row.deleteHint")}
            onClick={() => runDelete()}
            className="hidden size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground opacity-0 transition-[opacity,color] duration-150 group-hover/row:opacity-100 hover:text-red-400 focus-visible:opacity-100 focus-visible:outline-2 focus-visible:outline-brand [@media(hover:hover)_and_(pointer:fine)]:flex"
          >
            <Trash2 className="size-4" aria-hidden="true" />
          </button>
        )}
      </div>
      <span ref={tintRef} aria-hidden="true" className="pointer-events-none absolute inset-0 opacity-0" />
      <span
        ref={waveRef}
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 origin-left opacity-0"
        style={{ backgroundColor: color }}
      />
    </div>
  );
}
