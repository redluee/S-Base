"use client";

import { type RefObject, useEffect, useRef, useSyncExternalStore } from "react";

const noSubscribe = () => () => {};

export function useMounted(): boolean {
  return useSyncExternalStore(
    noSubscribe,
    () => true,
    () => false,
  );
}

export function useScrollLock(active: boolean): void {
  useEffect(() => {
    if (!active) return;
    const { body, documentElement } = document;
    const previous = [body.style.overflow, documentElement.style.overflow];
    body.style.overflow = "hidden";
    documentElement.style.overflow = "hidden";
    return () => {
      body.style.overflow = previous[0];
      documentElement.style.overflow = previous[1];
    };
  }, [active]);
}

const FOCUSABLE = "a[href],button:not([disabled]),input:not([disabled]),select,textarea,video[controls]";

export function useFocusTrap(ref: RefObject<HTMLElement | null>, active: boolean): void {
  useEffect(() => {
    const node = ref.current;
    if (!active || !node) return;
    const before = document.activeElement as HTMLElement | null;
    node.focus({ preventScroll: true });
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== "Tab") return;
      const items = [...node.querySelectorAll<HTMLElement>(FOCUSABLE)].filter((item) => item.offsetParent !== null);
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      const outside = document.activeElement === node || !node.contains(document.activeElement);
      if (event.shiftKey && (outside || document.activeElement === first)) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    node.addEventListener("keydown", onKey);
    return () => {
      node.removeEventListener("keydown", onKey);
      before?.focus({ preventScroll: true });
    };
  }, [ref, active]);
}

/** Makes the browser back button (and Android back gesture) close an overlay. Returns the close function to use. */
export function useCloseOnBack(active: boolean, onClose: () => void): () => void {
  const close = useRef(onClose);
  const pushed = useRef(false);

  useEffect(() => {
    close.current = onClose;
  });

  useEffect(() => {
    if (!active) return;
    if (!window.history.state?.photoOverlay) {
      window.history.pushState({ ...window.history.state, photoOverlay: true }, "");
    }
    pushed.current = true;
    const onPop = () => {
      pushed.current = false;
      close.current();
    };
    window.addEventListener("popstate", onPop);
    return () => window.removeEventListener("popstate", onPop);
  }, [active]);

  return () => {
    if (pushed.current && window.history.state?.photoOverlay) window.history.back();
    else close.current();
  };
}

export function useKeyDown(handler: (event: KeyboardEvent) => void): void {
  const latest = useRef(handler);
  useEffect(() => {
    latest.current = handler;
  });
  useEffect(() => {
    const listener = (event: KeyboardEvent) => latest.current(event);
    window.addEventListener("keydown", listener);
    return () => window.removeEventListener("keydown", listener);
  }, []);
}

/** Puts an element in browser fullscreen where that exists (not on iPhone Safari); leaving it calls `onExit`. */
export function useFullscreen(ref: RefObject<HTMLElement | null>, onExit: () => void): void {
  const exit = useRef(onExit);
  useEffect(() => {
    exit.current = onExit;
  });
  useEffect(() => {
    const node = ref.current;
    if (!node?.requestFullscreen) return;
    let entered = document.fullscreenElement === node;
    const onChange = () => {
      if (document.fullscreenElement === node) entered = true;
      else if (entered) {
        entered = false;
        exit.current();
      }
    };
    document.addEventListener("fullscreenchange", onChange);
    if (!entered) node.requestFullscreen({ navigationUI: "hide" }).catch(() => {});
    return () => {
      document.removeEventListener("fullscreenchange", onChange);
      if (document.fullscreenElement === node) document.exitFullscreen().catch(() => {});
    };
  }, [ref]);
}
