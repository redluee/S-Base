"use client";

import { useCallback, useLayoutEffect, useRef } from "react";
import { EASE_OUT } from "@/components/motion/choreography";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";

const SLIDE_MS = 380;

export function useOptionFlip(ids: string[]) {
  const nodes = useRef(new Map<string, HTMLElement>());
  const lefts = useRef(new Map<string, number>());
  const order = useRef<string | null>(null);
  const key = ids.join("|");

  useLayoutEffect(() => {
    const next = new Map<string, number>();
    for (const [id, el] of nodes.current) next.set(id, el.offsetLeft);
    if (order.current !== null && order.current !== key && !prefersReducedMotion()) {
      for (const [id, left] of next) {
        const from = lefts.current.get(id);
        if (from === undefined || Math.abs(from - left) < 2) continue;
        nodes.current
          .get(id)
          ?.animate([{ transform: `translateX(${from - left}px)` }, { transform: "translateX(0)" }], {
            duration: SLIDE_MS,
            easing: EASE_OUT,
          });
      }
    }
    lefts.current = next;
    order.current = key;
  });

  return useCallback((id: string, el: HTMLElement | null) => {
    if (el) nodes.current.set(id, el);
    else nodes.current.delete(id);
  }, []);
}
