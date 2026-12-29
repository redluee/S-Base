"use client";

import { useEffect, useRef } from "react";

const TAKE_OVER_MS = 60;

/**
 * Calls `open` when the page was opened with `?new=1`, which stands for "open the window for a new one".
 * A moment later, because a window makes the page behind it inert and React first has to take that page over.
 */
export function useNewFromAddress(open: () => void) {
  const latest = useRef(open);
  useEffect(() => {
    latest.current = open;
  });

  useEffect(() => {
    const timer = setTimeout(() => {
      const query = new URLSearchParams(window.location.search);
      if (!query.has("new")) return;
      // Out of the address again, or a reload opens the window once more.
      query.delete("new");
      window.history.replaceState(null, "", `${window.location.pathname}${query.size ? `?${query}` : ""}`);
      latest.current();
    }, TAKE_OVER_MS);
    return () => clearTimeout(timer);
  }, []);
}
