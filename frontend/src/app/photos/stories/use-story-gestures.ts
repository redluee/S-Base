"use client";

import { type PointerEvent, useEffect, useRef, useState } from "react";
import { classifySwipe } from "../viewer/gesture";

export interface StoryGestures {
  onTap: (side: "left" | "right") => void;
  onHold: (holding: boolean) => void;
  onSwipe: (swipe: "next" | "previous" | "close") => void;
}

export function useStoryGestures({ onTap, onHold, onSwipe }: StoryGestures) {
  const [drag, setDrag] = useState({ x: 0, y: 0 });
  const press = useRef<{ x: number; y: number; id: number; held: boolean } | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const cancelTimer = () => {
    if (timer.current) clearTimeout(timer.current);
    timer.current = null;
  };

  useEffect(() => cancelTimer, []);

  const finish = (event: PointerEvent<HTMLElement>) => {
    const from = press.current;
    if (!from || from.id !== event.pointerId) return;
    press.current = null;
    cancelTimer();
    setDrag({ x: 0, y: 0 });
    if (from.held) onHold(false);
    if (event.type === "pointercancel") return;
    const dx = event.clientX - from.x;
    const dy = event.clientY - from.y;
    const swipe = classifySwipe(dx, dy);
    if (swipe) return onSwipe(swipe);
    if (from.held || Math.hypot(dx, dy) > 10) return;
    const box = event.currentTarget.getBoundingClientRect();
    onTap(event.clientX < box.left + box.width / 2 ? "left" : "right");
  };

  return {
    drag,
    handlers: {
      onPointerDown: (event: PointerEvent<HTMLElement>) => {
        if (!event.isPrimary || event.button !== 0 || (event.target as HTMLElement).closest("button,a")) return;
        event.currentTarget.setPointerCapture(event.pointerId);
        press.current = { x: event.clientX, y: event.clientY, id: event.pointerId, held: false };
        cancelTimer();
        timer.current = setTimeout(() => {
          if (!press.current) return;
          press.current.held = true;
          onHold(true);
        }, 220);
      },
      onPointerMove: (event: PointerEvent<HTMLElement>) => {
        const from = press.current;
        if (from) setDrag({ x: event.clientX - from.x, y: Math.max(0, event.clientY - from.y) });
      },
      onPointerUp: finish,
      onPointerCancel: finish,
    },
  };
}
