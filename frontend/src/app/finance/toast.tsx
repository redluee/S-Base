"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { cx } from "./ui";

const VISIBLE_MS = 2400;
const EXIT_MS = 350;

interface ToastState {
  id: number;
  message: string;
  shown: boolean;
}

/** One global toast. `show(message)` replaces any toast on screen and hides it after 2.4s. */
export function useToast() {
  const [toast, setToast] = useState<ToastState | null>(null);
  const timers = useRef<ReturnType<typeof setTimeout>[]>([]);
  const counter = useRef(0);

  const clear = () => {
    timers.current.forEach(clearTimeout);
    timers.current = [];
  };

  const show = useCallback((message: string) => {
    clear();
    const id = ++counter.current;
    setToast({ id, message, shown: false });
    requestAnimationFrame(() => requestAnimationFrame(() => {
      setToast((current) => current?.id === id ? { ...current, shown: true } : current);
    }));
    timers.current = [
      setTimeout(() => setToast((current) => current?.id === id ? { ...current, shown: false } : current), VISIBLE_MS),
      setTimeout(() => setToast((current) => current?.id === id ? null : current), VISIBLE_MS + EXIT_MS),
    ];
  }, []);

  useEffect(() => clear, []);

  return { show, toast };
}

export function Toast({ toast }: { toast: ToastState | null }) {
  const [host, setHost] = useState<HTMLElement | null>(null);
  useEffect(() => {
    const frame = requestAnimationFrame(() => setHost(document.body));
    return () => cancelAnimationFrame(frame);
  }, []);
  if (!host) return null;
  return createPortal(
    <div
      data-fin=""
      role="status"
      className="pointer-events-none stick-bottom fixed inset-x-0 bottom-[calc(96px+env(safe-area-inset-bottom))] z-[60] flex justify-center px-4 font-fin-sans"
    >
      {toast && (
        <span
          key={toast.id}
          className={cx(
            "flex items-center gap-2.5 rounded-full bg-fin-fg px-[18px] py-3 text-sm font-semibold text-fin-bg shadow-fin-float transition-[opacity,translate,scale] [transition-duration:260ms,520ms,520ms] [transition-timing-function:ease,var(--ease-fin-pop),var(--ease-fin-pop)]",
            toast.shown ? "translate-y-0 scale-100 opacity-100" : "translate-y-4 scale-90 opacity-0",
          )}
        >
          <svg viewBox="0 0 24 24" aria-hidden="true" className="size-3.5 shrink-0 text-fin-accent-deep light:text-[color-mix(in_oklab,var(--color-fin-accent)_45%,white)]">
            <circle cx="12" cy="12" r="10" fill="currentColor" />
          </svg>
          {toast.message}
        </span>
      )}
    </div>,
    host,
  );
}
