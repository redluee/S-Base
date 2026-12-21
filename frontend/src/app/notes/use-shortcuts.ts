"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import { readStored, type Screen, writeStored } from "./screen-state";
import { mapShortcut } from "./shortcuts";

const HINTS_KEY = "notes.shortcutHints";
const listeners = new Set<() => void>();

const subscribe = (listener: () => void) => {
  listeners.add(listener);
  return () => listeners.delete(listener);
};

export function useShortcuts(onScreen: (screen: Screen) => void) {
  const stored = useSyncExternalStore(subscribe, () => readStored(HINTS_KEY), () => null);
  const [override, setOverride] = useState<boolean | null>(null);
  const hints = override ?? stored === "1";

  const setHints = (next: boolean) => {
    setOverride(next);
    writeStored(HINTS_KEY, next ? "1" : "0");
    for (const listener of listeners) listener();
  };

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const target = e.target instanceof HTMLElement ? e.target : null;
      const action = mapShortcut({
        key: e.key,
        ctrlKey: e.ctrlKey,
        metaKey: e.metaKey,
        altKey: e.altKey,
        target,
      });
      if (!action) return;
      e.preventDefault();
      if (action.kind === "screen") onScreen(action.screen);
      else setHints(!hints);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  });

  return { hints, toggleHints: () => setHints(!hints) };
}
