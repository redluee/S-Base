"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { copyText } from "@/lib/clipboard";
import { haptic } from "./haptics";

export type CopyState = "idle" | "copied" | "failed";

const FEEDBACK_MS = 1400;

export function useCopy(onCopied?: () => void) {
  const [state, setState] = useState<CopyState>("idle");
  const timer = useRef<number | undefined>(undefined);
  const copiedRef = useRef(onCopied);

  useEffect(() => {
    copiedRef.current = onCopied;
  });

  useEffect(() => () => window.clearTimeout(timer.current), []);

  const copy = useCallback(async (text: string) => {
    if (!text.trim()) return;
    const ok = await copyText(text);
    if (ok) haptic("tick");
    setState(ok ? "copied" : "failed");
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => {
      setState("idle");
      if (ok) copiedRef.current?.();
    }, FEEDBACK_MS);
  }, []);

  return { state, copy };
}
