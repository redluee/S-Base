"use client";

import { X } from "lucide-react";
import { useEffect, useSyncExternalStore } from "react";
import { createPortal } from "react-dom";
import { t } from "@/lib/lang";
import { dismissToast, toastStore } from "./toast";
import { useMounted } from "./overlay-hooks";

export function ToastHost() {
  const toast = useSyncExternalStore(toastStore.subscribe, toastStore.get, () => null);
  const mounted = useMounted();

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => dismissToast(toast.id), 8000);
    return () => clearTimeout(timer);
  }, [toast]);

  if (!mounted) return null;
  return createPortal(
    <div role="status" className="pointer-events-none stick-bottom fixed bottom-[calc(1rem+env(safe-area-inset-bottom))] left-4 z-[90]">
      {toast && (
        <div className="pointer-events-auto flex min-h-12 max-w-[calc(100vw-2rem)] items-center gap-3 rounded-xl bg-white py-1 pr-1 pl-4 text-sm text-zinc-900">
          <span>{toast.message}</span>
          {toast.undo && (
            <button
              type="button"
              onClick={() => {
                toast.undo?.();
                dismissToast(toast.id);
              }}
              className="min-h-11 shrink-0 cursor-pointer rounded-lg bg-zinc-800 px-4 font-medium text-white"
            >
              {t("photos.undo")}
            </button>
          )}
          <button
            type="button"
            onClick={() => dismissToast(toast.id)}
            aria-label={t("photos.closeMessage")}
            className="grid size-11 shrink-0 cursor-pointer place-items-center rounded-lg"
          >
            <X className="size-5" />
          </button>
        </div>
      )}
    </div>,
    document.body,
  );
}
