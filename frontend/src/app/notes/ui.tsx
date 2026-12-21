"use client";

import { CloudOff, Loader2, RefreshCw } from "lucide-react";
import { type ButtonHTMLAttributes, type ReactNode, useEffect } from "react";
import { NOTES_ACCENTS, NOTES_CONTEXT_ACCENT, type NotesContext } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { NotesStore } from "./store-types";

export const contextColor = (context: NotesContext | null) =>
  context ? NOTES_ACCENTS[NOTES_CONTEXT_ACCENT[context]] : "#8a8a8a";

export function ContextDot({ context }: { context: NotesContext | null }) {
  return (
    <span aria-hidden="true" className="inline-block size-2 shrink-0 rounded-full" style={{ background: contextColor(context) }} />
  );
}

export const focusRing = "focus-visible:outline-2 focus-visible:outline-brand";

export const chipClass = (active: boolean) =>
  cn(
    "inline-flex min-h-11 shrink-0 items-center gap-1.5 rounded-lg px-3 text-[13px] font-medium whitespace-nowrap",
    "motion-safe:transition-colors focus-visible:outline-2 focus-visible:outline-brand",
    active
      ? "bg-foreground/[0.12] text-foreground ring-1 ring-foreground/15"
      : "bg-foreground/[0.04] text-muted-foreground hover:bg-foreground/[0.08] hover:text-foreground",
  );

interface ChipProps extends Omit<ButtonHTMLAttributes<HTMLButtonElement>, "type"> {
  active: boolean;
  children: ReactNode;
}

export function Chip({ active, className, children, ...rest }: ChipProps) {
  return (
    <button type="button" aria-pressed={active} className={cn(chipClass(active), className)} {...rest}>
      {children}
    </button>
  );
}

export function SyncIndicator({ store }: { store: NotesStore }) {
  const { syncState, pendingCount } = store;
  if (syncState === "outdated")
    return (
      <button
        type="button"
        onClick={() => window.location.reload()}
        className="inline-flex min-h-11 items-center gap-1.5 rounded-lg px-3 text-xs text-[#ff9f1c] hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
      >
        <RefreshCw className="size-3.5" aria-hidden="true" />
        {t("notes.sync.outdated")}
      </button>
    );
  const label =
    syncState === "offline"
      ? t("notes.sync.offline")
      : syncState === "error"
        ? t("notes.sync.error")
        : store.failedCount > 0 ? t("notes.sync.failed", { count: String(store.failedCount) })
        : pendingCount > 0
          ? t("notes.sync.pending", { count: String(pendingCount) })
          : syncState === "syncing"
            ? t("notes.sync.syncing")
            : t("notes.sync.ok");
  return (
    <span role="status" className="inline-flex min-h-11 items-center gap-1.5 px-2 text-xs text-muted-foreground">
      {syncState === "offline" ? <CloudOff className="size-3.5" aria-hidden="true" /> : null}
      {syncState === "syncing" ? <Loader2 className="size-3.5 motion-safe:animate-spin" aria-hidden="true" /> : null}
      {label}
    </span>
  );
}

export interface ToastState {
  message: string;
  undo?: () => void;
}

export function Toast({ toast, onClose }: { toast: ToastState | null; onClose: () => void }) {
  useEffect(() => {
    if (!toast) return;
    const timer = window.setTimeout(onClose, 6000);
    return () => window.clearTimeout(timer);
  }, [toast, onClose]);
  if (!toast) return null;
  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed inset-x-4 bottom-[calc(88px+env(safe-area-inset-bottom))] z-50 mx-auto flex max-w-md items-center gap-3 rounded-xl border border-border bg-card px-4 py-2 text-sm md:bottom-6"
    >
      <span className="flex-1">{toast.message}</span>
      {toast.undo ? (
        <button
          type="button"
          className="min-h-11 min-w-11 rounded-lg px-2 font-medium text-brand focus-visible:outline-2 focus-visible:outline-brand"
          onClick={() => {
            toast.undo?.();
            onClose();
          }}
        >
          {t("notes.undo")}
        </button>
      ) : null}
      <button type="button" className="min-h-11 min-w-11 rounded-lg px-2 text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand" onClick={onClose}>
        {t("notes.close")}
      </button>
    </div>
  );
}

export function EmptyState({ children }: { children: ReactNode }) {
  return <p className="text-sm text-muted-foreground">{children}</p>;
}

export function SectionTitle({ children }: { children: ReactNode }) {
  return <h2 className="mb-2 text-xs font-medium tracking-wide text-muted-foreground uppercase">{children}</h2>;
}

export async function copyForAi(text: string, onToast: (toast: ToastState) => void): Promise<void> {
  try {
    await navigator.clipboard.writeText(text);
    onToast({ message: t("notes.ai.copied") });
  } catch {
    onToast({ message: t("notes.ai.copyFailed") });
  }
}
