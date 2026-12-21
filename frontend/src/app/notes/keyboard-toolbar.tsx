"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { t } from "@/lib/lang";
import type { CaptureKind } from "./capture-actions";

const ACTIONS: { kind: CaptureKind; label: string }[] = [
  { kind: "task", label: "notes.capture.saveTask" },
  { kind: "question", label: "notes.capture.saveQuestion" },
  { kind: "toTry", label: "notes.capture.saveToTry" },
];

const subscribeNever = () => () => {};
const isCoarsePointer = () => window.matchMedia("(pointer: coarse)").matches;

export function KeyboardToolbar({
  focused,
  disabled,
  onPick,
}: {
  focused: boolean;
  disabled: boolean;
  onPick: (kind: CaptureKind) => void;
}) {
  const coarse = useSyncExternalStore(subscribeNever, isCoarsePointer, () => false);
  const [bottom, setBottom] = useState(0);

  useEffect(() => {
    const viewport = window.visualViewport;
    if (!coarse || !focused || !viewport) return;
    const place = () => setBottom(Math.max(0, window.innerHeight - (viewport.offsetTop + viewport.height)));
    place();
    viewport.addEventListener("resize", place);
    viewport.addEventListener("scroll", place);
    return () => {
      viewport.removeEventListener("resize", place);
      viewport.removeEventListener("scroll", place);
    };
  }, [coarse, focused]);

  if (!coarse || !focused) return null;
  return (
    <div
      role="toolbar"
      aria-label={t("notes.capture.toolbar")}
      style={{ bottom }}
      className="fixed inset-x-0 z-40 flex gap-2 border-t border-border bg-card px-3 py-1"
    >
      {ACTIONS.map((action) => (
        <button
          key={action.kind}
          type="button"
          disabled={disabled}
          onPointerDown={(e) => e.preventDefault()}
          onClick={() => onPick(action.kind)}
          className="min-h-11 flex-1 rounded-lg bg-foreground/[0.08] px-3 text-sm font-medium disabled:opacity-40 focus-visible:outline-2 focus-visible:outline-brand"
        >
          {t(action.label)}
        </button>
      ))}
    </div>
  );
}
