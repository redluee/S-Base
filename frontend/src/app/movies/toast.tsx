"use client";

import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from "react";
import { createPortal } from "react-dom";
import { Check } from "lucide-react";

const TOAST_MS = 3200;
const noop = () => () => {};

/** Short confirmation messages: `show(text)` replaces the current one, which hides after a few seconds. */
export function useToast() {
  const [toast, setToast] = useState<{ id: number; text: string } | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const show = useCallback((text: string) => {
    if (timer.current) clearTimeout(timer.current);
    setToast((current) => ({ id: (current?.id ?? 0) + 1, text }));
    timer.current = setTimeout(() => setToast(null), TOAST_MS);
  }, []);
  useEffect(
    () => () => {
      if (timer.current) clearTimeout(timer.current);
    },
    [],
  );
  return { toast, show };
}

/** Polite live region, always mounted so screen readers announce each new message; floats above the mobile nav. */
export function Toast({ toast }: { toast: { id: number; text: string } | null }) {
  const client = useSyncExternalStore(
    noop,
    () => true,
    () => false,
  );
  if (!client) return null;
  return createPortal(
    <div
      data-mov=""
      role="status"
      aria-live="polite"
      className="pointer-events-none stick-bottom fixed inset-x-0 bottom-[calc(100px+env(safe-area-inset-bottom))] z-[60] flex justify-center px-4 font-mov-sans lg:bottom-8"
    >
      {toast && (
        <p
          key={toast.id}
          className="flex max-w-[480px] animate-mov-rise items-center gap-2.5 rounded-full bg-mov-light py-3 pr-5 pl-3.5 text-sm font-semibold text-mov-light-ink shadow-mov-nav"
        >
          <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-mov-accent text-mov-accent-ink">
            <Check className="size-3.5" strokeWidth={3} aria-hidden="true" />
          </span>
          <span className="min-w-0">{toast.text}</span>
        </p>
      )}
    </div>,
    document.body,
  );
}
