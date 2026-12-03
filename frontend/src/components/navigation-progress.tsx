"use client";

import { Suspense, useEffect, useRef } from "react";
import { usePathname, useSearchParams } from "next/navigation";
import {
  NAVIGATION_PROGRESS_CEILING,
  NAVIGATION_PROGRESS_DELAY_MS,
  NAVIGATION_PROGRESS_START,
  NAVIGATION_PROGRESS_TIMEOUT_MS,
  startsClientNavigation,
  trickle,
} from "@/lib/navigation-progress";

const TRICKLE_INTERVAL_MS = 250;
const FADE_MS = 200;
const PENDING_ATTRIBUTE = "data-navigating";

export function NavigationProgress() {
  return (
    <Suspense fallback={null}>
      <NavigationProgressBar />
    </Suspense>
  );
}

function NavigationProgressBar() {
  const pathname = usePathname();
  const search = useSearchParams().toString();
  const bar = useRef<HTMLDivElement>(null);
  const finish = useRef<() => void>(() => {});

  useEffect(() => {
    const element = bar.current;
    if (!element) return;
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
    let progress = 0;
    let shown = false;
    let pendingAnchor: HTMLAnchorElement | null = null;
    let showTimer: number | undefined;
    let trickleTimer: number | undefined;
    let fadeTimer: number | undefined;
    let resetTimer: number | undefined;
    let timeoutTimer: number | undefined;

    const paint = (opacity: number) => {
      element.style.transform = `scaleX(${progress})`;
      element.style.opacity = String(opacity);
    };

    const clearTimers = () => {
      window.clearTimeout(showTimer);
      window.clearInterval(trickleTimer);
      window.clearTimeout(fadeTimer);
      window.clearTimeout(resetTimer);
      window.clearTimeout(timeoutTimer);
    };

    const releaseAnchor = () => {
      pendingAnchor?.removeAttribute(PENDING_ATTRIBUTE);
      pendingAnchor?.removeAttribute("aria-busy");
      pendingAnchor = null;
    };

    const complete = () => {
      clearTimers();
      releaseAnchor();
      if (!shown) return;
      shown = false;
      progress = 1;
      paint(1);
      fadeTimer = window.setTimeout(() => {
        paint(0);
        resetTimer = window.setTimeout(() => {
          element.style.transition = "none";
          progress = 0;
          paint(0);
          void element.offsetWidth;
          element.style.transition = "";
        }, FADE_MS);
      }, FADE_MS);
    };

    const start = (anchor: HTMLAnchorElement) => {
      clearTimers();
      releaseAnchor();
      pendingAnchor = anchor;
      anchor.setAttribute(PENDING_ATTRIBUTE, "");
      anchor.setAttribute("aria-busy", "true");
      timeoutTimer = window.setTimeout(complete, NAVIGATION_PROGRESS_TIMEOUT_MS);
      if (shown) return;
      showTimer = window.setTimeout(() => {
        shown = true;
        element.style.transition = "none";
        progress = reducedMotion.matches ? NAVIGATION_PROGRESS_CEILING / 2 : NAVIGATION_PROGRESS_START;
        paint(1);
        void element.offsetWidth;
        element.style.transition = "";
        if (reducedMotion.matches) return;
        trickleTimer = window.setInterval(() => {
          progress = trickle(progress);
          paint(1);
        }, TRICKLE_INTERVAL_MS);
      }, NAVIGATION_PROGRESS_DELAY_MS);
    };

    const onClick = (event: MouseEvent) => {
      if (!(event.target instanceof Element)) return;
      const anchor = event.target.closest("a[href]");
      if (!(anchor instanceof HTMLAnchorElement)) return;
      const navigates = startsClientNavigation(
        event,
        { href: anchor.href, target: anchor.target, download: anchor.hasAttribute("download") },
        window.location.href,
      );
      if (navigates) start(anchor);
    };

    finish.current = complete;
    document.addEventListener("click", onClick, true);
    window.addEventListener("popstate", complete);
    window.addEventListener("pageshow", complete);
    return () => {
      document.removeEventListener("click", onClick, true);
      window.removeEventListener("popstate", complete);
      window.removeEventListener("pageshow", complete);
      clearTimers();
      releaseAnchor();
      finish.current = () => {};
    };
  }, []);

  useEffect(() => {
    finish.current();
  }, [pathname, search]);

  return (
    <div
      ref={bar}
      aria-hidden="true"
      className="pointer-events-none fixed inset-x-0 top-0 z-[200] h-0.5 origin-left [transform:scaleX(0)] bg-brand opacity-0 transition-[transform,opacity] duration-200 ease-out"
    />
  );
}
