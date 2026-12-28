"use client";

import { type PointerEvent, useEffect, useRef, useState, type WheelEvent } from "react";
import { clampZoom, classifySwipe, NO_ZOOM, type Swipe, zoomAt, type Zoom } from "./gesture";

interface Point {
  x: number;
  y: number;
}

export function useStageGestures(zoomable: boolean, onSwipe: (swipe: Exclude<Swipe, null>) => void) {
  const [zoom, setZoom] = useState<Zoom>(NO_ZOOM);
  const [drag, setDrag] = useState<Point>({ x: 0, y: 0 });
  const [node, setNode] = useState<HTMLDivElement | null>(null);
  const pointers = useRef(new Map<number, Point>());
  const start = useRef({ x: 0, y: 0, zoom: NO_ZOOM, distance: 0, pinched: false });
  const lastTap = useRef({ time: 0, x: 0, y: 0 });

  const relative = (point: Point) => {
    const box = node?.getBoundingClientRect();
    return box ? { x: point.x - box.left - box.width / 2, y: point.y - box.top - box.height / 2 } : point;
  };
  const clamp = (next: Zoom) => clampZoom(next, node?.clientWidth ?? 0, node?.clientHeight ?? 0);
  const spread = () => {
    const [a, b] = [...pointers.current.values()];
    return { distance: Math.hypot(a.x - b.x, a.y - b.y), centre: { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 } };
  };

  useEffect(() => {
    if (!node) return;
    const stop = (event: globalThis.WheelEvent) => event.preventDefault();
    node.addEventListener("wheel", stop, { passive: false });
    return () => node.removeEventListener("wheel", stop);
  }, [node]);

  const onPointerDown = (event: PointerEvent) => {
    if ((event.target as HTMLElement).closest("button,a")) return;
    pointers.current.set(event.pointerId, { x: event.clientX, y: event.clientY });
    if (pointers.current.size === 2) {
      start.current = { ...start.current, zoom, distance: spread().distance, pinched: true };
      setDrag({ x: 0, y: 0 });
    } else {
      start.current = { x: event.clientX, y: event.clientY, zoom, distance: 0, pinched: false };
    }
  };

  const onPointerMove = (event: PointerEvent) => {
    if (!pointers.current.has(event.pointerId)) return;
    pointers.current.set(event.pointerId, { x: event.clientX, y: event.clientY });
    const from = start.current;
    if (pointers.current.size === 2) {
      if (!zoomable || !from.distance) return;
      const { distance, centre } = spread();
      const point = relative(centre);
      setZoom(clamp(zoomAt(from.zoom, Math.min(5, Math.max(1, (from.zoom.scale * distance) / from.distance)), point.x, point.y)));
      return;
    }
    if (from.pinched) return;
    const dx = event.clientX - from.x;
    const dy = event.clientY - from.y;
    if (from.zoom.scale > 1) setZoom(clamp({ scale: from.zoom.scale, x: from.zoom.x + dx, y: from.zoom.y + dy }));
    else setDrag({ x: dx, y: Math.max(0, dy) });
  };

  const onPointerUp = (event: PointerEvent) => {
    if (!pointers.current.delete(event.pointerId) || pointers.current.size > 0) return;
    setDrag({ x: 0, y: 0 });
    const from = start.current;
    if (from.pinched || event.type === "pointercancel") return;
    const dx = event.clientX - from.x;
    const dy = event.clientY - from.y;
    if (Math.hypot(dx, dy) < 10) {
      const previous = lastTap.current;
      const now = event.timeStamp;
      lastTap.current = { time: now, x: event.clientX, y: event.clientY };
      if (zoomable && now - previous.time < 320 && Math.hypot(event.clientX - previous.x, event.clientY - previous.y) < 30) {
        const point = relative({ x: event.clientX, y: event.clientY });
        setZoom(zoom.scale > 1 ? NO_ZOOM : clamp(zoomAt(NO_ZOOM, 2.5, point.x, point.y)));
        lastTap.current.time = 0;
      }
      return;
    }
    if (from.zoom.scale > 1) return;
    const swipe = classifySwipe(dx, dy);
    if (swipe) onSwipe(swipe);
  };

  const onWheel = (event: WheelEvent) => {
    if (!zoomable) return;
    const point = relative({ x: event.clientX, y: event.clientY });
    const scale = Math.min(5, Math.max(1, zoom.scale * Math.exp(-event.deltaY / 300)));
    setZoom(clamp(zoomAt(zoom, scale, point.x, point.y)));
  };

  return {
    ref: setNode,
    zoom,
    drag,
    handlers: { onPointerDown, onPointerMove, onPointerUp, onPointerCancel: onPointerUp, onWheel },
  };
}
