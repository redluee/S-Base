"use client";

import { useCallback, useEffect, useRef, useTransition } from "react";
import { usePathname, useRouter } from "next/navigation";
import { keepPlace } from "@/lib/keep-place";
import { beginPageRefresh, endPageRefresh } from "@/lib/page-refresh";

const AGAIN_MS = 300;
const AGAIN_MAX_MS = 20_000;

/**
 * Next.js shows a page from its cache after the browser's back or forward button, as it was before later changes.
 * This asks the server for the current version, and once more when the user changed something in the meantime.
 * A change of only the query or hash does not count.
 */
export function RefreshOnBack() {
  const router = useRouter();
  const pathname = usePathname();
  const fromHistory = useRef(false);
  const wait = useRef(AGAIN_MS);
  const [refreshing, startRefresh] = useTransition();

  const refresh = useCallback(() => {
    beginPageRefresh();
    keepPlace();
    startRefresh(() => router.refresh());
  }, [router]);

  useEffect(() => {
    if (refreshing || !endPageRefresh()) return;
    const again = setTimeout(refresh, wait.current);
    wait.current = Math.min(wait.current * 2, AGAIN_MAX_MS);
    return () => clearTimeout(again);
  }, [refreshing, refresh]);

  useEffect(() => {
    const onPopState = () => {
      fromHistory.current = true;
    };
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) refresh();
    };
    window.addEventListener("popstate", onPopState);
    window.addEventListener("pageshow", onPageShow);
    return () => {
      window.removeEventListener("popstate", onPopState);
      window.removeEventListener("pageshow", onPageShow);
    };
  }, [refresh]);

  useEffect(() => {
    if (!fromHistory.current) return;
    fromHistory.current = false;
    wait.current = AGAIN_MS;
    refresh();
  }, [pathname, refresh]);

  return null;
}
