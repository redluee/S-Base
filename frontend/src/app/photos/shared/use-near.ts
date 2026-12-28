"use client";

import { useCallback, useEffect, useRef, useState } from "react";

export function useNear(margin = "1200px") {
  const [near, setNear] = useState(false);
  const [node, setNode] = useState<HTMLElement | null>(null);

  useEffect(() => {
    if (!node) return;
    const observer = new IntersectionObserver(([entry]) => setNear(entry.isIntersecting), { rootMargin: margin });
    observer.observe(node);
    return () => observer.disconnect();
  }, [node, margin]);

  return [setNode, near] as const;
}

/** Calls `onReach` whenever the sentinel is close to the viewport; re-arms when `key` changes. */
export function useReachEnd(enabled: boolean, onReach: () => void, key: unknown) {
  const callback = useRef(onReach);
  const [node, setNode] = useState<HTMLElement | null>(null);

  useEffect(() => {
    callback.current = onReach;
  });

  useEffect(() => {
    if (!node || !enabled) return;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) callback.current();
      },
      { rootMargin: "900px" },
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [node, enabled, key]);

  return useCallback((element: HTMLElement | null) => setNode(element), []);
}
