"use client";

import { type MouseEvent, type PointerEvent, useEffect, useRef } from "react";

export const LONG_PRESS_MS = 450;
export const LONG_PRESS_TOLERANCE = 10;

export interface Point {
  x: number;
  y: number;
}

export function movedTooFar(start: Point, current: Point, tolerance = LONG_PRESS_TOLERANCE): boolean {
  return Math.hypot(current.x - start.x, current.y - start.y) > tolerance;
}

export function isInteractive(target: EventTarget | null): boolean {
  return target instanceof Element && target.closest("a, button, input, textarea, select, [role=menu]") !== null;
}

/** Fires `onLongPress` after holding still for LONG_PRESS_MS; moving, scrolling or lifting cancels it. */
export function useLongPress(onLongPress: () => void, ms = LONG_PRESS_MS) {
  const timer = useRef<number | null>(null);
  const start = useRef<Point | null>(null);
  const fired = useRef(false);

  const cancel = () => {
    if (timer.current !== null) window.clearTimeout(timer.current);
    timer.current = null;
    start.current = null;
  };

  useEffect(() => {
    window.addEventListener("scroll", cancel, { passive: true, capture: true });
    return () => {
      window.removeEventListener("scroll", cancel, { capture: true });
      if (timer.current !== null) window.clearTimeout(timer.current);
    };
  }, []);

  return {
    onPointerDown(e: PointerEvent) {
      fired.current = false;
      if (e.button !== 0 || isInteractive(e.target)) return;
      cancel();
      start.current = { x: e.clientX, y: e.clientY };
      timer.current = window.setTimeout(() => {
        timer.current = null;
        fired.current = true;
        navigator.vibrate?.(10);
        onLongPress();
      }, ms);
    },
    onPointerMove(e: PointerEvent) {
      if (start.current && movedTooFar(start.current, { x: e.clientX, y: e.clientY })) cancel();
    },
    onPointerUp: cancel,
    onPointerCancel: cancel,
    onPointerLeave: cancel,
    onContextMenu(e: MouseEvent) {
      if (fired.current || start.current) e.preventDefault();
    },
  };
}
