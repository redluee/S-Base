"use client";

import { useEffect, useState } from "react";
import { useReducedMotion } from "@/components/motion/use-reduced-motion";

const DURATION = 820;

interface TweenState<T> {
  from: T;
  to: T;
  progress: number;
}

/**
 * JS tween from the design (~820ms): when `target` changes, the shown value moves from whatever is
 * on screen to the new target. Starts from `initial` on mount. Reduced motion jumps to the target.
 */
export function useTween<T>(
  target: T,
  initial: T,
  mix: (from: T, to: T, progress: number) => T,
  ease: (progress: number) => number,
  equal: (a: T, b: T) => boolean = Object.is,
): T {
  const reduced = useReducedMotion();
  const [state, setState] = useState<TweenState<T>>(() => ({ from: initial, to: target, progress: 0 }));
  let current = state;
  if (!equal(target, state.to)) {
    current = { from: mix(state.from, state.to, ease(state.progress)), to: target, progress: 0 };
    setState(current);
  }
  const running = current.progress < 1;
  const to = current.to;

  useEffect(() => {
    if (!running) return;
    let start: number | null = null;
    let frame = requestAnimationFrame(function step(time) {
      start ??= time;
      const progress = Math.min(1, (time - start) / DURATION);
      setState((value) => (value.to === to ? { ...value, progress } : value));
      if (progress < 1) frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [running, to]);

  if (reduced) return target;
  return current.progress >= 1 ? current.to : mix(current.from, current.to, ease(current.progress));
}

export const mixNumber = (from: number, to: number, progress: number) => from + (to - from) * progress;

export function mixList(from: number[], to: number[], progress: number): number[] {
  return to.map((value, index) => {
    const start = from[index] ?? value;
    return start + (value - start) * progress;
  });
}

export function sameList(a: number[], b: number[]): boolean {
  return a.length === b.length && a.every((value, index) => value === b[index]);
}
