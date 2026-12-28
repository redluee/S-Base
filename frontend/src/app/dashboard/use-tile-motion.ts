"use client";

import { type PointerEvent, useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { EASE_OUT } from "@/components/motion/choreography";
import { haptic } from "@/components/motion/haptics";
import { edgeScrollSpeed, exceedsThreshold, MOUSE_DRAG_THRESHOLD_PX } from "@/components/motion/reorder-helpers";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import type { ModuleId } from "@/lib/modules";
import type { PlacedTile } from "./tile-layout";

const MOVE_MS = 420;
const MOVE_ANIMATION = "tile-move";

interface Drag {
  id: ModuleId;
  tile: HTMLElement;
  x: number;
  y: number;
  startX: number;
  startY: number;
  grabX: number;
  grabY: number;
  active: boolean;
  /** Tile under the pointer that already gave way; it must be left before it can move again. */
  passed: string | null;
  frame: number;
}

const tilesIn = (grid: HTMLElement) => grid.querySelectorAll<HTMLElement>("[data-tile]");
const isCompact = (tile: HTMLElement) => tile.dataset.size === "compact";

/**
 * Lets tiles glide and resize to their new place whenever the arrangement changes, and lets one tile be
 * dragged over the others, which make room while it moves. Call `capture` right before a change.
 */
export function useTileMotion(tiles: PlacedTile[], onMove: (id: ModuleId, target: ModuleId) => void) {
  const grid = useRef<HTMLElement>(null);
  const before = useRef<Map<string, DOMRect> | null>(null);
  const drag = useRef<Drag | null>(null);
  const stop = useRef<() => void>(() => {});
  const onMoveRef = useRef(onMove);
  const [draggedId, setDraggedId] = useState<ModuleId | null>(null);

  useEffect(() => {
    onMoveRef.current = onMove;
  });
  useEffect(() => () => stop.current(), []);

  const capture = useCallback(() => {
    if (!grid.current) return;
    const origin = grid.current.getBoundingClientRect();
    before.current = new Map(
      [...tilesIn(grid.current)].map((tile) => {
        const box = tile.getBoundingClientRect();
        return [tile.dataset.tile!, new DOMRect(box.x - origin.x, box.y - origin.y, box.width, box.height)];
      }),
    );
  }, []);

  const follow = useCallback(() => {
    const current = drag.current;
    if (!current?.active || !grid.current) return;
    const { tile } = current;
    const origin = grid.current.getBoundingClientRect();
    const x = current.x - origin.x - tile.offsetLeft - Math.min(current.grabX, tile.offsetWidth - 16);
    const y = current.y - origin.y - tile.offsetTop - Math.min(current.grabY, tile.offsetHeight - 16);
    tile.style.transform = `translate(${x}px, ${y}px) scale(1.03)`;
  }, []);

  useLayoutEffect(() => {
    const from = before.current;
    before.current = null;
    if (!from || !grid.current) return;
    const calm = prefersReducedMotion();
    const elements = [...tilesIn(grid.current)];
    for (const tile of elements) {
      for (const animation of tile.getAnimations()) if (animation.id === MOVE_ANIMATION) animation.cancel();
    }
    const origin = grid.current.getBoundingClientRect();
    for (const tile of elements) {
      const old = from.get(tile.dataset.tile!);
      if (!old || calm || tile === drag.current?.tile) continue;
      const box = tile.getBoundingClientRect();
      const x = old.x - (box.x - origin.x);
      const y = old.y - (box.y - origin.y);
      if (Math.abs(x) + Math.abs(y) + Math.abs(old.width - box.width) + Math.abs(old.height - box.height) < 1) continue;
      tile.animate(
        [
          { transform: `translate(${x}px, ${y}px)`, width: `${old.width}px`, height: `${old.height}px` },
          { transform: "none", width: `${box.width}px`, height: `${box.height}px` },
        ],
        { id: MOVE_ANIMATION, duration: MOVE_MS, easing: EASE_OUT },
      );
    }
    follow();
  }, [tiles, follow]);

  const makeRoom = useCallback(() => {
    const current = drag.current;
    if (!current || !grid.current) return;
    const origin = grid.current.getBoundingClientRect();
    const x = current.x - origin.x;
    const y = current.y - origin.y;
    const over = [...tilesIn(grid.current)].find(
      (tile) =>
        tile !== current.tile &&
        isCompact(tile) === isCompact(current.tile) &&
        x >= tile.offsetLeft &&
        x < tile.offsetLeft + tile.offsetWidth &&
        y >= tile.offsetTop &&
        y < tile.offsetTop + tile.offsetHeight,
    );
    const target = over?.dataset.tile ?? null;
    if (target === current.passed) return;
    current.passed = target;
    if (!target) return;
    haptic("tick");
    onMoveRef.current(current.id, target as ModuleId);
  }, []);

  /** Starts a drag: with the mouse from anywhere on the tile, by touch from its grip so the page still scrolls. */
  const grab = useCallback(
    (event: PointerEvent<HTMLElement>, id: ModuleId) => {
      if (drag.current || !event.isPrimary || event.button !== 0) return;
      const target = event.target as Element;
      const onGrip = target.closest("[data-grip]") !== null;
      if (!onGrip && (event.pointerType !== "mouse" || target.closest("button"))) return;
      const tile = event.currentTarget;
      const box = tile.getBoundingClientRect();
      const { pointerId } = event;
      const current: Drag = {
        id,
        tile,
        x: event.clientX,
        y: event.clientY,
        startX: event.clientX,
        startY: event.clientY,
        grabX: event.clientX - box.x,
        grabY: event.clientY - box.y,
        active: false,
        passed: null,
        frame: 0,
      };
      drag.current = current;

      const tick = () => {
        const speed = edgeScrollSpeed(current.y, window.innerHeight);
        if (speed !== 0) window.scrollBy(0, speed);
        follow();
        makeRoom();
        current.frame = requestAnimationFrame(tick);
      };
      const move = (moved: globalThis.PointerEvent) => {
        if (moved.pointerId !== pointerId) return;
        current.x = moved.clientX;
        current.y = moved.clientY;
        if (current.active || !exceedsThreshold(current.x - current.startX, current.y - current.startY, MOUSE_DRAG_THRESHOLD_PX)) return;
        current.active = true;
        haptic("tick");
        setDraggedId(id);
        tick();
      };
      const end = (ended?: globalThis.PointerEvent) => {
        if (ended && ended.pointerId !== pointerId) return;
        cancelAnimationFrame(current.frame);
        window.removeEventListener("pointermove", move);
        window.removeEventListener("pointerup", end);
        window.removeEventListener("pointercancel", end);
        stop.current = () => {};
        drag.current = null;
        if (!current.active) return;
        const from = tile.style.transform;
        tile.style.transform = "";
        setDraggedId(null);
        if (!prefersReducedMotion()) {
          tile.animate([{ transform: from, zIndex: 30 }, { transform: "none", zIndex: 30 }], { id: MOVE_ANIMATION, duration: MOVE_MS, easing: EASE_OUT });
        }
      };
      window.addEventListener("pointermove", move);
      window.addEventListener("pointerup", end);
      window.addEventListener("pointercancel", end);
      stop.current = () => end();
    },
    [follow, makeRoom],
  );

  return { grid, capture, grab, draggedId };
}
