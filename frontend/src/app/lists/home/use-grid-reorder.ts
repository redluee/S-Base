"use client";

import { useCallback, useEffect, useLayoutEffect, useRef, useState, type CSSProperties, type KeyboardEvent, type PointerEvent } from "react";
import { claimGesture, LONG_PRESS_MS, releaseGesture } from "@/components/motion/gestures";
import { haptic } from "@/components/motion/haptics";
import {
  edgeScrollSpeed,
  exceedsThreshold,
  LONG_PRESS_CANCEL_PX,
  MOUSE_DRAG_THRESHOLD_PX,
  type Move,
} from "@/components/motion/reorder-helpers";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { moveByStep, moveOnto, targetAt, type TileRect } from "./grid-reorder-helpers";

interface Press {
  id: string;
  pointerId: number;
  type: string;
  startX: number;
  startY: number;
  x: number;
  y: number;
  scroll: number;
  el: HTMLElement;
  active: boolean;
  timer: number | null;
}

export interface DragView {
  id: string;
  dx: number;
  dy: number;
  target: string | null;
}

const tileSelector = "[data-list-tile]";

function measure(): TileRect[] {
  return Array.from(document.querySelectorAll<HTMLElement>(tileSelector)).map((el) => {
    const r = el.getBoundingClientRect();
    return { id: el.dataset.listTile ?? "", left: r.left, top: r.top, width: r.width, height: r.height };
  });
}

export function useGridReorder(ids: string[], onMove: (id: string, move: Move<string>) => void) {
  const [drag, setDrag] = useState<DragView | null>(null);
  const idsRef = useRef(ids);
  const onMoveRef = useRef(onMove);
  const press = useRef<Press | null>(null);
  const suppressClick = useRef(false);
  const settle = useRef<{ id: string; rect: DOMRect } | null>(null);
  const frame = useRef<number | null>(null);
  const cleanup = useRef<() => void>(() => {});

  useEffect(() => {
    idsRef.current = ids;
    onMoveRef.current = onMove;
  });

  useEffect(() => () => cleanup.current(), []);

  useLayoutEffect(() => {
    const pending = settle.current;
    settle.current = null;
    if (!pending || prefersReducedMotion()) return;
    const el = document.querySelector<HTMLElement>(`[data-list-tile="${pending.id}"]`);
    if (!el) return;
    const now = el.getBoundingClientRect();
    el.animate(
      [{ transform: `translate(${pending.rect.left - now.left}px, ${pending.rect.top - now.top}px) scale(1.03)` }, { transform: "none" }],
      { duration: 260, easing: "cubic-bezier(0.22, 1.2, 0.36, 1)" },
    );
  }, [ids]);

  const update = useCallback(() => {
    const p = press.current;
    if (!p?.active) return;
    const dx = p.x - p.startX;
    const dy = p.y - p.startY + (window.scrollY - p.scroll);
    const target = targetAt(measure(), p.id, p.x, p.y);
    setDrag((current) => (current && current.dx === dx && current.dy === dy && current.target === target ? current : { id: p.id, dx, dy, target }));
  }, []);

  const finish = useCallback(
    (commit: boolean) => {
      const p = press.current;
      press.current = null;
      cleanup.current();
      if (!p) return;
      if (p.timer) window.clearTimeout(p.timer);
      releaseGesture(p.pointerId);
      if (!p.active) return;
      suppressClick.current = true;
      window.setTimeout(() => (suppressClick.current = false), 0);
      const target = commit ? targetAt(measure(), p.id, p.x, p.y) : null;
      const move = target ? moveOnto(idsRef.current, p.id, target) : null;
      if (move) {
        settle.current = { id: p.id, rect: p.el.getBoundingClientRect() };
        haptic("tick");
        onMoveRef.current(p.id, move);
      }
      setDrag(null);
    },
    [],
  );

  const activate = useCallback(
    (p: Press) => {
      if (!claimGesture(p.pointerId, "reorder")) return;
      p.active = true;
      p.scroll = window.scrollY;
      p.startX = p.x;
      p.startY = p.y;
      p.el.setPointerCapture?.(p.pointerId);
      haptic("pop");
      update();
      const block = (event: TouchEvent) => {
        if (event.cancelable) event.preventDefault();
      };
      window.addEventListener("touchmove", block, { passive: false });
      const previous = cleanup.current;
      cleanup.current = () => {
        previous();
        window.removeEventListener("touchmove", block);
      };
      const tick = () => {
        const current = press.current;
        if (!current?.active) return;
        const speed = edgeScrollSpeed(current.y, window.innerHeight);
        if (speed !== 0) {
          window.scrollBy(0, speed);
          update();
        }
        frame.current = requestAnimationFrame(tick);
      };
      frame.current = requestAnimationFrame(tick);
    },
    [update],
  );

  const onPointerDown = (event: PointerEvent<HTMLElement>, id: string) => {
    if (!event.isPrimary || (event.pointerType === "mouse" && event.button !== 0)) return;
    const p: Press = {
      id,
      pointerId: event.pointerId,
      type: event.pointerType,
      startX: event.clientX,
      startY: event.clientY,
      x: event.clientX,
      y: event.clientY,
      scroll: window.scrollY,
      el: event.currentTarget,
      active: false,
      timer: null,
    };
    press.current = p;
    if (p.type !== "mouse") p.timer = window.setTimeout(() => press.current === p && activate(p), LONG_PRESS_MS);
    const move = (e: globalThis.PointerEvent) => {
      if (e.pointerId !== p.pointerId) return;
      p.x = e.clientX;
      p.y = e.clientY;
      if (!p.active) {
        const far = exceedsThreshold(p.x - p.startX, p.y - p.startY, p.type === "mouse" ? MOUSE_DRAG_THRESHOLD_PX : LONG_PRESS_CANCEL_PX);
        if (!far) return;
        if (p.type === "mouse") activate(p);
        else finish(false);
        return;
      }
      e.preventDefault();
      update();
    };
    const up = (e: globalThis.PointerEvent) => e.pointerId === p.pointerId && finish(e.type === "pointerup");
    const blockMenu = (e: Event) => p.active && e.preventDefault();
    window.addEventListener("pointermove", move, { passive: false });
    window.addEventListener("pointerup", up);
    window.addEventListener("pointercancel", up);
    window.addEventListener("contextmenu", blockMenu);
    cleanup.current = () => {
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", up);
      window.removeEventListener("pointercancel", up);
      window.removeEventListener("contextmenu", blockMenu);
      if (frame.current !== null) cancelAnimationFrame(frame.current);
      frame.current = null;
      cleanup.current = () => {};
    };
  };

  const tileProps = (id: string) => {
    const dragging = drag?.id === id;
    const style: CSSProperties | undefined = dragging
      ? { transform: `translate3d(${drag.dx}px, ${drag.dy}px, 0) scale(1.03)`, position: "relative", zIndex: 30, transition: "none", touchAction: "none" }
      : undefined;
    return {
      dragging,
      dropTarget: drag?.target === id,
      style,
      onPointerDown: (event: PointerEvent<HTMLElement>) => onPointerDown(event, id),
      onClickCapture: (event: { stopPropagation: () => void; preventDefault: () => void }) => {
        if (!suppressClick.current) return;
        event.stopPropagation();
        event.preventDefault();
      },
      onKeyDown: (event: KeyboardEvent<HTMLElement>) => {
        if (!event.altKey || (event.key !== "ArrowLeft" && event.key !== "ArrowRight" && event.key !== "ArrowUp" && event.key !== "ArrowDown")) return;
        const move = moveByStep(idsRef.current, id, event.key === "ArrowLeft" || event.key === "ArrowUp" ? -1 : 1);
        if (!move) return;
        event.preventDefault();
        onMoveRef.current(id, move);
      },
    };
  };

  return { dragging: drag !== null, tileProps };
}
