"use client";

import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { ChevronLeft, ChevronRight, Pencil, Shuffle, X } from "lucide-react";
import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CopyButton } from "@/components/motion/copy-button";
import { useCopy } from "@/components/motion/use-copy";
import { quoteCopyText, quoteTier, shuffled, stepIndex, swipeDirection, type Tier } from "./collection-logic";

const SIZES: Record<Tier, string> = {
  0: "text-4xl sm:text-6xl leading-tight",
  1: "text-3xl sm:text-5xl leading-snug",
  2: "text-2xl sm:text-4xl leading-snug",
  3: "text-xl sm:text-3xl leading-relaxed",
  4: "text-base sm:text-2xl leading-relaxed",
};

const control =
  "flex size-11 items-center justify-center rounded-full text-white/70 transition-[color,background-color,scale] duration-150 hover:bg-white/10 hover:text-white active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand";

interface Props {
  quotes: ListItem[];
  startId: string;
  color: string;
  onClose: () => void;
  onEdit: (id: string) => void;
}

export function QuoteReader({ quotes, startId, color, onClose, onEdit }: Props) {
  const [order, setOrder] = useState<string[]>(() => quotes.map((q) => q.id));
  const [at, setAt] = useState(() => Math.max(0, order.indexOf(startId)));
  const [mixed, setMixed] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const touch = useRef<{ x: number; y: number } | null>(null);
  const { state, copy } = useCopy();
  const byId = new Map(quotes.map((q) => [q.id, q]));
  const live = order.filter((id) => byId.has(id));
  const quote = byId.get(live[Math.min(at, live.length - 1)] ?? "");

  const go = (direction: 1 | -1) => {
    setAt((i) => stepIndex(i, direction, live.length));
  };
  const handlers = useRef({ go, onClose });
  useEffect(() => {
    handlers.current = { go, onClose };
  });

  useEffect(() => {
    const origin = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    root.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        e.preventDefault();
        e.stopPropagation();
        handlers.current.onClose();
      } else if (e.key === "ArrowRight" || e.key === "ArrowLeft") {
        e.preventDefault();
        e.stopPropagation();
        handlers.current.go(e.key === "ArrowRight" ? 1 : -1);
      } else if (e.key === "Tab" && root.current) {
        const focusable = [...root.current.querySelectorAll<HTMLElement>("button:not([disabled])")];
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (e.shiftKey && (document.activeElement === first || document.activeElement === root.current)) {
          e.preventDefault();
          last?.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first?.focus();
        }
      }
    };
    document.addEventListener("keydown", onKey, true);
    const overflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.removeEventListener("keydown", onKey, true);
      document.body.style.overflow = overflow;
      if (origin?.isConnected) origin.focus({ preventScroll: true });
    };
  }, []);

  useEffect(() => {
    if (!quote) onClose();
  }, [quote, onClose]);

  if (!quote) return null;
  const shuffle = () => {
    const current = quote.id;
    const next = mixed ? quotes.map((q) => q.id) : shuffled(quotes.map((q) => q.id));
    setOrder(next);
    setAt(Math.max(0, next.indexOf(current)));
    setMixed(!mixed);
  };

  return createPortal(
    <div
      ref={root}
      role="dialog"
      aria-modal="true"
      aria-label={t("lists.collection.reader.label")}
      tabIndex={-1}
      className="fixed inset-0 z-[70] flex touch-pan-y flex-col bg-black text-white outline-none motion-safe:animate-[todo-fade-up_240ms_cubic-bezier(0.23,1,0.32,1)_both]"
      onTouchStart={(e) => {
        const point = e.touches[0];
        touch.current = e.target instanceof Element && e.target.closest("button") ? null : { x: point.clientX, y: point.clientY };
      }}
      onTouchEnd={(e) => {
        const start = touch.current;
        touch.current = null;
        const point = e.changedTouches[0];
        const step = start ? swipeDirection(point.clientX - start.x, point.clientY - start.y) : null;
        if (step) go(step);
      }}
    >
      <div className="flex items-center justify-between px-3 pt-[max(0.5rem,env(safe-area-inset-top))]">
        <span className="px-2 text-sm text-white/50 tabular-nums" aria-live="polite">
          {t("lists.collection.reader.position", { n: String(Math.min(at, live.length - 1) + 1), total: String(live.length) })}
        </span>
        <button type="button" className={control} aria-label={t("lists.collection.reader.close")} onClick={onClose}>
          <X className="size-5" aria-hidden="true" />
        </button>
      </div>
      <div className="flex min-h-0 flex-1 items-center justify-center overflow-y-auto px-6 py-6 sm:px-16">
        <figure
          key={quote.id}
          className="mx-auto w-full max-w-3xl motion-safe:animate-[todo-fade-up_320ms_cubic-bezier(0.23,1,0.32,1)_both]"
        >
          <span aria-hidden="true" className="block font-serif text-6xl leading-none" style={{ color }}>
            {"\u201C"}
          </span>
          <blockquote className={cn("font-serif text-pretty", SIZES[quoteTier(quote.title.length)])}>{quote.title}</blockquote>
          {quote.author && <figcaption className="mt-6 text-base text-white/60 sm:text-lg">{`\u2014 ${quote.author}`}</figcaption>}
        </figure>
      </div>
      <div className="flex items-center justify-between gap-1 px-3 pb-[max(1rem,env(safe-area-inset-bottom))]">
        <button type="button" className={control} aria-label={t("lists.collection.reader.prev")} onClick={() => go(-1)}>
          <ChevronLeft className="size-6" aria-hidden="true" />
        </button>
        <div className="flex items-center gap-1">
          <button
            type="button"
            className={cn(control, mixed && "text-brand hover:text-brand")}
            aria-pressed={mixed}
            aria-label={t("lists.collection.reader.shuffle")}
            title={t("lists.collection.reader.shuffle")}
            onClick={shuffle}
          >
            <Shuffle className="size-5" aria-hidden="true" />
          </button>
          <CopyButton state={state} label={t("lists.collection.reader.copy")} description={t("lists.collection.reader.copyHint")} onCopy={() => void copy(quoteCopyText(quote))} />
          <button type="button" className={control} aria-label={t("lists.collection.reader.edit")} title={t("lists.collection.reader.edit")} onClick={() => onEdit(quote.id)}>
            <Pencil className="size-5" aria-hidden="true" />
          </button>
        </div>
        <button type="button" className={control} aria-label={t("lists.collection.reader.next")} onClick={() => go(1)}>
          <ChevronRight className="size-6" aria-hidden="true" />
        </button>
      </div>
    </div>,
    document.body,
  );
}
