"use client";

import { useEffect, useRef, type RefObject } from "react";
import { useReducedMotion } from "@/components/motion/use-reduced-motion";

/** Springs the element from `from` back to scale 1 whenever `trigger` changes (not on mount). */
export function usePop(ref: RefObject<Element | null>, trigger: string, from: number, duration: number, easing: string) {
  const reduced = useReducedMotion();
  const previous = useRef(trigger);
  useEffect(() => {
    if (previous.current === trigger) return;
    previous.current = trigger;
    if (reduced || !ref.current?.animate) return;
    ref.current.animate([{ scale: from }, { scale: 1 }], { duration, easing });
  }, [ref, trigger, from, duration, easing, reduced]);
}
