"use client";

import { Check } from "lucide-react";
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";
import { cn } from "@/lib/utils";
import { FOCUS } from "./styles";

interface ToastAction {
  label: string;
  run: () => void;
}
type ShowToast = (text: string, action?: ToastAction) => void;

const TOAST_MS = 4000;
/** Long enough to read the message, decide and reach the button. */
const ACTION_MS = 10_000;

const ToastContext = createContext<ShowToast>(() => {});
export const useToast = () => useContext(ToastContext);

/** Says that something worked. Lives in the layout, so the message stays while a saved form gives way to its list. */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [toast, setToast] = useState<{ id: number; text: string; action?: ToastAction } | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const stop = useCallback(() => {
    if (timer.current) clearTimeout(timer.current);
  }, []);
  const hideAfter = useCallback(
    (ms: number) => {
      stop();
      timer.current = setTimeout(() => setToast(null), ms);
    },
    [stop],
  );
  const show = useCallback<ShowToast>(
    (text, action) => {
      setToast((current) => ({ id: (current?.id ?? 0) + 1, text, action }));
      hideAfter(action ? ACTION_MS : TOAST_MS);
    },
    [hideAfter],
  );
  useEffect(() => stop, [stop]);

  const live = useMemo(
    () => (
      <div
        role="status"
        className="pointer-events-none fixed inset-x-0 bottom-[calc(1rem+env(safe-area-inset-bottom))] z-[60] flex justify-center px-4"
      >
        {toast && (
          <div
            key={toast.id}
            onPointerEnter={stop}
            onPointerLeave={() => hideAfter(TOAST_MS)}
            onFocus={stop}
            onBlur={() => hideAfter(TOAST_MS)}
            className="pointer-events-auto flex max-w-md items-center gap-2.5 rounded-xl bg-popover py-1.5 pr-2 pl-3.5 text-sm text-foreground ring-1 ring-foreground/20 animate-in fade-in slide-in-from-bottom-2"
          >
            <Check className="size-4 text-brand" aria-hidden="true" />
            <span className="min-w-0 py-2 pr-1.5 wrap-anywhere">{toast.text}</span>
            {toast.action && (
              <button
                type="button"
                onClick={() => {
                  toast.action?.run();
                  setToast(null);
                }}
                className={cn("min-h-11 shrink-0 cursor-pointer rounded-lg px-3 font-semibold text-foreground hover:bg-secondary", FOCUS)}
              >
                {toast.action.label}
              </button>
            )}
          </div>
        )}
      </div>
    ),
    [toast, stop, hideAfter],
  );

  return (
    <ToastContext value={show}>
      {children}
      {live}
    </ToastContext>
  );
}
