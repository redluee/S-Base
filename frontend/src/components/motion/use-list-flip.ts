"use client";

import { useCallback, useLayoutEffect, useRef } from "react";
import { flipDeltas, sameOrder } from "./block-motion";
import { EASE_OUT } from "./choreography";
import { prefersReducedMotion } from "./use-reduced-motion";

const SLIDE_MS = 360;

export function useListFlip<Id extends string | number = number>(ids: Id[]) {
  const container = useRef<HTMLDivElement>(null);
  const rows = useRef(new Map<Id, HTMLElement>());
  const tops = useRef(new Map<Id, number>());
  const order = useRef<Id[] | null>(null);
  const visual = useRef<Map<Id, number> | null>(null);

  const measure = useCallback(() => {
    const next = new Map<Id, number>();
    for (const [id, el] of rows.current) next.set(id, el.offsetTop);
    return next;
  }, []);

  useLayoutEffect(() => {
    const next = measure();
    const before = visual.current ?? tops.current;
    visual.current = null;
    const moved = order.current !== null && !sameOrder(order.current, ids);
    if (moved && !prefersReducedMotion()) {
      for (const [id, delta] of flipDeltas(before, next)) {
        rows.current
          .get(id)
          ?.animate([{ transform: `translateY(${delta}px)` }, { transform: "translateY(0)" }], {
            duration: SLIDE_MS,
            easing: EASE_OUT,
          });
      }
    }
    tops.current = next;
    order.current = ids;
  });

  const captureVisual = useCallback(() => {
    const box = container.current?.getBoundingClientRect();
    if (!box) return;
    const next = new Map<Id, number>();
    for (const [id, el] of rows.current) next.set(id, el.getBoundingClientRect().top - box.top);
    visual.current = next;
  }, []);

  const trackRow = useCallback((id: Id, el: HTMLElement | null) => {
    if (el) rows.current.set(id, el);
    else rows.current.delete(id);
  }, []);

  const containerRef = useCallback(
    (el: HTMLDivElement | null) => {
      container.current = el;
      if (!el) return;
      const observer = new ResizeObserver(() => {
        tops.current = measure();
      });
      observer.observe(el);
      return () => {
        observer.disconnect();
        container.current = null;
      };
    },
    [measure],
  );

  return { containerRef, trackRow, captureVisual };
}
