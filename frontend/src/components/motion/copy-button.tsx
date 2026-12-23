"use client";

import { Check, Copy, X } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { CopyState } from "./use-copy";

interface Props {
  state: CopyState;
  label: string;
  description: string;
  disabled?: boolean;
  keepFocus?: boolean;
  onCopy: () => void;
}

const ICONS = { idle: Copy, copied: Check, failed: X };

export const headerButton =
  "flex min-h-11 shrink-0 items-center gap-1.5 rounded-lg px-2.5 text-xs text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand disabled:pointer-events-none disabled:opacity-40";

export function CopyButton({ state, label, description, disabled, keepFocus, onCopy }: Props) {
  const Icon = ICONS[state];
  return (
    <button
      type="button"
      disabled={disabled}
      aria-label={state === "idle" ? description : undefined}
      onPointerDown={keepFocus ? (e) => e.preventDefault() : undefined}
      onClick={onCopy}
      className={cn(
        headerButton,
        state === "copied" && "text-brand hover:text-brand",
        state === "failed" && "text-red-400 hover:text-red-400",
      )}
    >
      <Icon className="size-4" aria-hidden="true" />
      <span aria-live="polite">
        {state === "copied" ? t("common.copy.copied") : state === "failed" ? t("common.copy.failed") : label}
      </span>
    </button>
  );
}
