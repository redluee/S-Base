"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef } from "react";
import { useDiscardConfirm } from "@/components/ui/form-overlay";
import { useBackButton } from "./use-back-button";
import { isPreviousPage } from "./way-back";

/** The link that was pressed, when it leads away from this page in this tab. */
function linkAway(event: MouseEvent): HTMLAnchorElement | null {
  if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return null;
  const link = event.target instanceof Element ? event.target.closest<HTMLAnchorElement>("a[href]") : null;
  if (!link || link.target === "_blank" || link.hasAttribute("download")) return null;
  const samePage = link.pathname === location.pathname && link.search === location.search;
  return link.origin !== location.origin || samePage ? null : link;
}

/** Asks before a page with unsaved input is left: by a link, the back button, or closing the tab. */
export function useLeaveGuard(isDirty: () => boolean) {
  const router = useRouter();
  const { confirmDiscard, dialog } = useDiscardConfirm({ hint: "cashflow.leaveHint", confirm: "cashflow.leaveConfirm" });
  const leaving = useRef(false);
  const latest = useRef({ isDirty, confirmDiscard });
  useEffect(() => {
    latest.current = { isDirty, confirmDiscard };
  });

  /** Whether there is something to ask. When the answer is to leave, `goOn` does that. */
  const askFirst = useCallback((goOn: () => void) => {
    if (leaving.current || !latest.current.isDirty()) return false;
    void latest.current.confirmDiscard().then((discard) => {
      if (!discard) return;
      leaving.current = true;
      goOn();
    });
    return true;
  }, []);
  useBackButton(askFirst);

  /** The page that is gone back to comes from memory, without what was saved here. */
  const refreshAfterBack = useCallback(
    () => window.addEventListener("popstate", () => router.refresh(), { once: true }),
    [router],
  );

  /** Leaves without asking, for after a save. This page itself does not stay in the history. */
  const done = useCallback(
    (href: string) => {
      leaving.current = true;
      if (isPreviousPage(href)) {
        refreshAfterBack();
        router.back();
      } else {
        router.replace(href);
        router.refresh();
      }
    },
    [router, refreshAfterBack],
  );

  /** For a save that stays on the page: gives it the address of the record, so a reload opens that again. */
  const moveTo = useCallback(
    (href: string) => {
      history.replaceState(history.state, "", href);
      refreshAfterBack();
    },
    [refreshAfterBack],
  );

  useEffect(() => {
    function onClick(event: MouseEvent) {
      const link = linkAway(event);
      if (!link || !askFirst(() => link.click())) return;
      event.preventDefault();
      event.stopPropagation();
    }
    function onBeforeUnload(event: BeforeUnloadEvent) {
      if (!leaving.current && latest.current.isDirty()) event.preventDefault();
    }
    window.addEventListener("beforeunload", onBeforeUnload);
    // On the window, before the loading bar on the document sees the click of a link that may not be followed.
    window.addEventListener("click", onClick, true);
    return () => {
      window.removeEventListener("beforeunload", onBeforeUnload);
      window.removeEventListener("click", onClick, true);
    };
  }, [askFirst]);

  return { done, moveTo, dialog };
}
