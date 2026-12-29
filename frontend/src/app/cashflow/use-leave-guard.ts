"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef } from "react";
import { useDiscardConfirm } from "@/components/ui/form-overlay";

function linkOf(event: MouseEvent): URL | null {
  if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return null;
  const link = event.target instanceof Element ? event.target.closest<HTMLAnchorElement>("a[href]") : null;
  if (!link || link.target === "_blank" || link.hasAttribute("download")) return null;
  const url = new URL(link.href);
  const samePage = url.pathname === location.pathname && url.search === location.search;
  return url.origin === location.origin && !samePage ? url : null;
}

/**
 * Asks before a page with unsaved input is left: by a link, the back button, or closing the tab.
 * Leave with `leave(href)`, which asks when needed, or with `done(href)` after saving, which never asks.
 */
export function useLeaveGuard(dirty: boolean) {
  const router = useRouter();
  const { confirmDiscard, dialog } = useDiscardConfirm();
  const leaving = useRef(false);
  const guarded = useRef(false);
  const ask = useRef(confirmDiscard);
  useEffect(() => {
    ask.current = confirmDiscard;
  });

  const done = useCallback(
    (href: string) => {
      leaving.current = true;
      // Replaces the extra history entry of the guard, so the back button keeps working as before.
      if (guarded.current) router.replace(href);
      else router.push(href);
    },
    [router],
  );
  const leave = useCallback(
    async (href: string) => {
      if (dirty && !(await ask.current())) return;
      done(href);
    },
    [dirty, done],
  );

  useEffect(() => {
    if (!dirty) return;
    if (!guarded.current) {
      // The back button first returns to this same page, which leaves the time to ask.
      history.pushState(history.state, "", location.href);
      guarded.current = true;
    }
    const onBeforeUnload = (event: BeforeUnloadEvent) => {
      if (!leaving.current) event.preventDefault();
    };
    const onClick = (event: MouseEvent) => {
      const url = leaving.current ? null : linkOf(event);
      if (!url) return;
      event.preventDefault();
      event.stopPropagation();
      void leave(url.pathname + url.search);
    };
    const onPopState = () => {
      if (leaving.current) return;
      void ask.current().then((discard) => {
        if (discard) {
          leaving.current = true;
          history.back();
        } else {
          history.pushState(history.state, "", location.href);
        }
      });
    };
    window.addEventListener("beforeunload", onBeforeUnload);
    window.addEventListener("popstate", onPopState);
    document.addEventListener("click", onClick, true);
    return () => {
      window.removeEventListener("beforeunload", onBeforeUnload);
      window.removeEventListener("popstate", onPopState);
      document.removeEventListener("click", onClick, true);
    };
  }, [dirty, leave]);

  return { leave, done, dialog };
}
