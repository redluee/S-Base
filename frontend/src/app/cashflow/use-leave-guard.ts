"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef } from "react";
import { useDiscardConfirm } from "@/components/ui/form-overlay";
import { lastAddress } from "./way-back";

function targetOf(event: MouseEvent): string | null {
  if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return null;
  const link = event.target instanceof Element ? event.target.closest<HTMLAnchorElement>("a[href]") : null;
  if (!link || link.target === "_blank" || link.hasAttribute("download")) return null;
  const url = new URL(link.href);
  const samePage = url.pathname === location.pathname && url.search === location.search;
  if (url.origin !== location.origin || samePage) return null;
  return link.hasAttribute("data-back") ? lastAddress(url.pathname) : url.pathname + url.search;
}

/**
 * Asks before a page with unsaved input is left: by a link, the back button, or closing the tab.
 * `fallback` is where the back button leads when there is no page before this one.
 *
 * While there is unsaved input, this page is in the history twice. The back button then first arrives at this same
 * page, which leaves the time to ask.
 */
export function useLeaveGuard(dirty: boolean, fallback: string) {
  const router = useRouter();
  const { confirmDiscard, dialog } = useDiscardConfirm();
  const leaving = useRef(false);
  /** Whether the page is on the second of its two places in the history. */
  const twice = useRef(false);
  const address = useRef("");
  const latest = useRef({ dirty, confirmDiscard });
  useEffect(() => {
    latest.current = { dirty, confirmDiscard };
  });

  /** Leaves without asking, for after a save. The list that is gone back to is made anew, with what was saved. */
  const done = useCallback(
    (href: string) => {
      leaving.current = true;
      if (twice.current) router.replace(href);
      else router.push(href);
      router.refresh();
    },
    [router],
  );

  /** For a save that stays on the page: gives it the address of the record, so a reload opens that again. */
  const moveTo = useCallback((href: string) => {
    address.current = href;
    history.replaceState(history.state, "", href);
  }, []);

  useEffect(() => {
    if (!dirty || twice.current) return;
    history.pushState(history.state, "", address.current || location.href);
    twice.current = true;
  }, [dirty]);

  useEffect(() => {
    async function leave(href: string) {
      if (latest.current.dirty && !(await latest.current.confirmDiscard())) return;
      leaving.current = true;
      if (twice.current) router.replace(href);
      else router.push(href);
    }
    /** From the second place, two steps back is the page before this one. */
    function goBack(steps: number) {
      leaving.current = true;
      // The page before this one comes from memory, without what was saved here.
      if (address.current) window.addEventListener("popstate", () => router.refresh(), { once: true });
      if (history.length > 2) history.go(-steps);
      else router.replace(fallback);
    }
    function onPopState() {
      if (leaving.current || !twice.current) return;
      twice.current = false;
      if (!latest.current.dirty) return goBack(1);
      if (address.current) history.replaceState(history.state, "", address.current);
      history.pushState(history.state, "", location.href);
      twice.current = true;
      void latest.current.confirmDiscard().then((discard) => discard && goBack(2));
    }
    function onClick(event: MouseEvent) {
      if (leaving.current || !(latest.current.dirty || twice.current)) return;
      const target = targetOf(event);
      if (!target) return;
      event.preventDefault();
      event.stopPropagation();
      void leave(target);
    }
    function onBeforeUnload(event: BeforeUnloadEvent) {
      if (!leaving.current && latest.current.dirty) event.preventDefault();
    }
    window.addEventListener("beforeunload", onBeforeUnload);
    window.addEventListener("popstate", onPopState);
    // On the window, before the loading bar on the document sees the click of a link that may not be followed.
    window.addEventListener("click", onClick, true);
    return () => {
      window.removeEventListener("beforeunload", onBeforeUnload);
      window.removeEventListener("popstate", onPopState);
      window.removeEventListener("click", onClick, true);
    };
  }, [router, fallback]);

  return { done, moveTo, dialog };
}
