"use client";

import { useEffect } from "react";
import { isIOS, isTyping } from "@/components/motion/platform";
import { viewportShift } from "@/lib/viewport-shift";

const SETTLE_MS = 150;
const KEYBOARD_MS = 400;

/**
 * iOS can keep fixed elements on the shorter page it uses while the keyboard is open, also after it has closed. A bar
 * at the bottom then hangs halfway up the screen. This measures how far off they are into `--viewport-shift`, which
 * the `stick-bottom` utility corrects for. Other browsers place fixed elements well, so nothing moves there.
 */
export function ViewportGuard() {
  useEffect(() => {
    const viewport = window.visualViewport;
    if (!viewport || !isIOS(navigator)) return;
    const root = document.documentElement;
    const probe = document.createElement("div");
    probe.setAttribute("aria-hidden", "true");
    probe.style.cssText = "position:fixed;bottom:0;left:0;width:0;height:0;visibility:hidden;pointer-events:none";
    document.body.append(probe);

    let settle: number | undefined;
    let nudge: number | undefined;
    const measure = () => {
      const shift = isTyping() ? 0 : viewportShift(probe.getBoundingClientRect().bottom, viewport);
      if (shift) root.style.setProperty("--viewport-shift", `${shift}px`);
      else root.style.removeProperty("--viewport-shift");
    };
    const schedule = () => {
      window.clearTimeout(settle);
      settle = window.setTimeout(measure, SETTLE_MS);
    };
    // A scroll makes iOS place its fixed elements again.
    const onFocusOut = () => {
      window.clearTimeout(nudge);
      nudge = window.setTimeout(() => {
        if (isTyping()) return;
        const { scrollX, scrollY } = window;
        window.scrollTo({ left: scrollX, top: scrollY > 0 ? scrollY - 1 : 1, behavior: "instant" });
        window.scrollTo({ left: scrollX, top: scrollY, behavior: "instant" });
        schedule();
      }, KEYBOARD_MS);
    };

    schedule();
    viewport.addEventListener("resize", schedule);
    viewport.addEventListener("scroll", schedule);
    window.addEventListener("scroll", schedule, { passive: true });
    window.addEventListener("pageshow", schedule);
    document.addEventListener("focusin", schedule);
    document.addEventListener("focusout", onFocusOut);
    return () => {
      window.clearTimeout(settle);
      window.clearTimeout(nudge);
      viewport.removeEventListener("resize", schedule);
      viewport.removeEventListener("scroll", schedule);
      window.removeEventListener("scroll", schedule);
      window.removeEventListener("pageshow", schedule);
      document.removeEventListener("focusin", schedule);
      document.removeEventListener("focusout", onFocusOut);
      probe.remove();
      root.style.removeProperty("--viewport-shift");
    };
  }, []);
  return null;
}
