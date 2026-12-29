"use client";

import { useRef, type PointerEvent, type ReactNode } from "react";
import { clampOffset, resolveSwipe, shouldEngage, swipeThreshold } from "./library-swipe";
import { cx } from "./ui";
import { useReducedMotion } from "@/components/motion/use-reduced-motion";

export interface SwipeRowProps {
  children: ReactNode;
  /** Swipe left (e.g. remove from the watchlist). */
  onSwipeLeft?: () => void;
  /** Swipe right (e.g. mark as watched). */
  onSwipeRight?: () => void;
  /** Labels shown under the row while swiping; the screen also renders explicit buttons for the same actions. */
  leftLabel?: string;
  rightLabel?: string;
  disabled?: boolean;
  className?: string;
}

interface Drag {
  id: number;
  x: number;
  y: number;
  t: number;
  engaged: boolean;
  threshold: number;
  armed: boolean;
}

const SETTLE = "transform 520ms var(--ease-mov-bounce)";

/**
 * Horizontal touch swipe with spring-back (same approach as the workout `SwipeTr`): it engages only on a mostly
 * horizontal drag, ignores buttons and links as start targets, and fires past the threshold or on a flick.
 * Mouse and keyboard users get the explicit buttons the screen renders. Reduced motion: no slide animation.
 */
export function SwipeRow({
  children,
  onSwipeLeft,
  onSwipeRight,
  leftLabel,
  rightLabel,
  disabled = false,
  className = "",
}: SwipeRowProps) {
  const wrap = useRef<HTMLDivElement>(null);
  const front = useRef<HTMLDivElement>(null);
  const drag = useRef<Drag | null>(null);
  const suppressClick = useRef(false);
  const reduced = useReducedMotion();
  const enabled = !disabled && Boolean(onSwipeLeft || onSwipeRight);

  function place(offset: number, animate: boolean) {
    const node = front.current;
    const box = wrap.current;
    if (!node || !box) return;
    node.style.transition = animate && !reduced ? SETTLE : "none";
    node.style.transform = offset === 0 ? "" : `translateX(${offset}px)`;
    if (offset < 0) box.dataset.dir = "left";
    else if (offset > 0) box.dataset.dir = "right";
    else if (!animate || reduced) delete box.dataset.dir;
  }

  function setArmed(armed: boolean) {
    const box = wrap.current;
    if (!box) return;
    if (armed) box.dataset.armed = "";
    else delete box.dataset.armed;
  }

  function onPointerDown(event: PointerEvent<HTMLDivElement>) {
    if (!enabled || event.pointerType === "mouse") return;
    if ((event.target as HTMLElement).closest("button, input, textarea, select")) return;
    drag.current = {
      id: event.pointerId,
      x: event.clientX,
      y: event.clientY,
      t: event.timeStamp,
      engaged: false,
      threshold: swipeThreshold(wrap.current?.clientWidth ?? 0),
      armed: false,
    };
  }

  function onPointerMove(event: PointerEvent<HTMLDivElement>) {
    const current = drag.current;
    if (!current || current.id !== event.pointerId) return;
    const dx = event.clientX - current.x;
    if (!current.engaged) {
      if (!shouldEngage(dx, event.clientY - current.y)) {
        if (Math.abs(event.clientY - current.y) > 12) drag.current = null;
        return;
      }
      current.engaged = true;
      front.current?.setPointerCapture?.(event.pointerId);
    }
    const offset = clampOffset(dx, current.threshold * 1.4, Boolean(onSwipeLeft), Boolean(onSwipeRight));
    place(offset, false);
    const armed = resolveSwipe(offset, current.threshold) !== null;
    if (armed !== current.armed) {
      current.armed = armed;
      setArmed(armed);
      if (armed && typeof navigator.vibrate === "function") navigator.vibrate(10);
    }
  }

  function release(event: PointerEvent<HTMLDivElement>, cancelled: boolean) {
    const current = drag.current;
    drag.current = null;
    if (!current || current.id !== event.pointerId || !current.engaged) return;
    suppressClick.current = true;
    setTimeout(() => {
      suppressClick.current = false;
    }, 0);
    const dx = event.clientX - current.x;
    const offset = clampOffset(dx, current.threshold * 1.4, Boolean(onSwipeLeft), Boolean(onSwipeRight));
    const velocity = dx / Math.max(1, event.timeStamp - current.t);
    const outcome = cancelled ? null : resolveSwipe(offset, current.threshold, velocity);
    setArmed(false);
    place(0, true);
    if (outcome === "left") onSwipeLeft?.();
    if (outcome === "right") onSwipeRight?.();
  }

  return (
    <div ref={wrap} className={cx("group/swipe relative isolate overflow-hidden rounded-mov-card", className)}>
      {enabled && (
        <div aria-hidden="true" className="absolute inset-0 -z-10">
          {onSwipeRight && (
            <div className="absolute inset-0 flex items-center justify-start bg-mov-accent/25 pl-6 text-sm font-semibold text-mov-accent opacity-0 transition-colors group-data-[armed]/swipe:bg-mov-accent group-data-[armed]/swipe:text-mov-accent-ink group-data-[dir=right]/swipe:opacity-100">
              {rightLabel}
            </div>
          )}
          {onSwipeLeft && (
            <div className="absolute inset-0 flex items-center justify-end bg-mov-danger/25 pr-6 text-sm font-semibold text-mov-danger opacity-0 transition-colors group-data-[armed]/swipe:bg-mov-danger group-data-[armed]/swipe:text-mov-danger-ink group-data-[dir=left]/swipe:opacity-100">
              {leftLabel}
            </div>
          )}
        </div>
      )}
      <div
        ref={front}
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={(event) => release(event, false)}
        onPointerCancel={(event) => release(event, true)}
        onTransitionEnd={() => {
          if (!front.current?.style.transform && wrap.current) delete wrap.current.dataset.dir;
        }}
        onClickCapture={(event) => {
          if (!suppressClick.current) return;
          suppressClick.current = false;
          event.preventDefault();
          event.stopPropagation();
        }}
        className={cx("relative", enabled && "touch-pan-y")}
      >
        {children}
      </div>
    </div>
  );
}
