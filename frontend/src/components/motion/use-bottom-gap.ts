"use client";

import { useEffect, useState } from "react";

/** Largest gap a browser toolbar can leave; anything taller is the on-screen keyboard, which the nav stays behind. */
const MAX_TOOLBAR_GAP = 160;

/**
 * Pixels to lift a bottom-fixed element so it stays on screen when the layout viewport reaches below
 * the visible one (mobile toolbars shown after a programmatic scroll). 0 when zoomed in or for the keyboard.
 */
export function bottomGap(layoutHeight: number, visibleHeight: number, visibleTop: number, scale: number): number {
  if (Math.abs(scale - 1) > 0.01) return 0;
  const gap = Math.round(layoutHeight - visibleHeight - visibleTop);
  return gap > 0 && gap <= MAX_TOOLBAR_GAP ? gap : 0;
}

/**
 * Lift that keeps a bottom-fixed element inside the visible viewport. Mobile browsers can leave fixed
 * elements against a stale, taller viewport after a tab change scrolls to the top, until the next scroll.
 */
export function useBottomGap(current: string): number {
  const [gap, setGap] = useState(0);
  useEffect(() => {
    const viewport = window.visualViewport;
    if (!viewport) return;
    const measure = () => setGap(bottomGap(window.innerHeight, viewport.height, viewport.offsetTop, viewport.scale));
    let frames = 0;
    let frame = requestAnimationFrame(function settle() {
      measure();
      if (++frames < 30) frame = requestAnimationFrame(settle);
    });
    viewport.addEventListener("resize", measure);
    viewport.addEventListener("scroll", measure);
    window.addEventListener("scroll", measure, { passive: true });
    return () => {
      cancelAnimationFrame(frame);
      viewport.removeEventListener("resize", measure);
      viewport.removeEventListener("scroll", measure);
      window.removeEventListener("scroll", measure);
    };
  }, [current]);
  return gap;
}
