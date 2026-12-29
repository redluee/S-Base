"use client";

import { useEffect, useRef } from "react";
import { usePathname, useRouter } from "next/navigation";

/**
 * Next.js shows a page from its cache after the browser's back or forward button, as it was before later changes.
 * This asks the server for the current version. A change of only the query or hash does not count.
 */
export function RefreshOnBack() {
  const router = useRouter();
  const pathname = usePathname();
  const fromHistory = useRef(false);

  useEffect(() => {
    const onPopState = () => {
      fromHistory.current = true;
    };
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) router.refresh();
    };
    window.addEventListener("popstate", onPopState);
    window.addEventListener("pageshow", onPageShow);
    return () => {
      window.removeEventListener("popstate", onPopState);
      window.removeEventListener("pageshow", onPageShow);
    };
  }, [router]);

  useEffect(() => {
    if (!fromHistory.current) return;
    fromHistory.current = false;
    router.refresh();
  }, [pathname, router]);

  return null;
}
