"use client";

import { useEffect, useRef, useState, type PointerEvent, type RefObject, type MouseEvent } from "react";
import { clampView, fitView, type MapView, type Point, type Size, zoomAt } from "./map-view";

const DRAG_SLOP = 6;

/** Pan, pinch, wheel and keyboard zoom for the map inside `ref`. The first view shows every point. */
export function useMapGestures(ref: RefObject<HTMLDivElement | null>, points: Point[]) {
  const [size, setSize] = useState<Size | null>(null);
  const [moved, setMoved] = useState<MapView | null>(null);
  const pointers = useRef(new Map<number, Point>());
  const dragged = useRef(false);
  const view = size ? (moved ?? fitView(points, size)) : null;
  const latest = useRef({ view, size });

  useEffect(() => {
    latest.current = { view, size };
  });

  const apply = (next: (view: MapView, size: Size) => MapView) => {
    const { view: current, size: area } = latest.current;
    if (!current || !area) return;
    const result = next(current, area);
    latest.current = { view: result, size: area };
    setMoved(result);
  };

  const local = (event: { clientX: number; clientY: number }): Point => {
    const box = ref.current!.getBoundingClientRect();
    return { x: event.clientX - box.left, y: event.clientY - box.top };
  };

  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    const observer = new ResizeObserver(([entry]) => {
      setSize({ width: entry.contentRect.width, height: entry.contentRect.height });
    });
    observer.observe(element);
    const wheel = (event: WheelEvent) => {
      event.preventDefault();
      const box = element.getBoundingClientRect();
      const at = { x: event.clientX - box.left, y: event.clientY - box.top };
      apply((current, area) => zoomAt(current, Math.exp(-event.deltaY / 300), at, area));
    };
    element.addEventListener("wheel", wheel, { passive: false });
    return () => {
      observer.disconnect();
      element.removeEventListener("wheel", wheel);
    };
    // `apply` only reads refs, so the listener never goes stale.
  }, [ref]);

  const zoom = (factor: number) =>
    apply((current, area) => zoomAt(current, factor, { x: area.width / 2, y: area.height / 2 }, area));

  const handlers = {
    onPointerDown: (event: PointerEvent) => {
      if (pointers.current.size === 0) dragged.current = false;
      pointers.current.set(event.pointerId, local(event));
    },
    onPointerMove: (event: PointerEvent) => {
      const before = pointers.current.get(event.pointerId);
      if (!before) return;
      const now = local(event);
      if (!dragged.current && pointers.current.size === 1 && Math.hypot(now.x - before.x, now.y - before.y) < DRAG_SLOP) return;
      if (!dragged.current) {
        dragged.current = true;
        for (const id of pointers.current.keys()) ref.current?.setPointerCapture(id);
      }
      const other = [...pointers.current].find(([id]) => id !== event.pointerId)?.[1];
      pointers.current.set(event.pointerId, now);
      apply((current, area) => {
        if (!other) return clampView({ ...current, x: current.x + now.x - before.x, y: current.y + now.y - before.y }, area);
        const middle = { x: (now.x + other.x) / 2, y: (now.y + other.y) / 2 };
        const panned = { ...current, x: current.x + (now.x - before.x) / 2, y: current.y + (now.y - before.y) / 2 };
        const spread = Math.hypot(before.x - other.x, before.y - other.y);
        return zoomAt(panned, spread > 0 ? Math.hypot(now.x - other.x, now.y - other.y) / spread : 1, middle, area);
      });
    },
    onPointerUp: (event: PointerEvent) => void pointers.current.delete(event.pointerId),
    onPointerCancel: (event: PointerEvent) => void pointers.current.delete(event.pointerId),
    onClickCapture: (event: MouseEvent) => {
      if (dragged.current) event.stopPropagation();
      dragged.current = false;
    },
  };

  return { view, handlers, zoom, zoomTo: (at: Point, factor: number) => apply((current, area) => zoomAt(current, factor, { x: at.x * current.scale + current.x, y: at.y * current.scale + current.y }, area)) };
}
