"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { appendUnique, canLoadMore } from "./infinite-list";
import { recall, remember, sameOrNext } from "./screen-memory";

export interface Page<T> {
  items: T[];
  hasMore: boolean;
}

export interface InfiniteList<T> {
  /** First page plus every page loaded since, without duplicates. */
  items: T[];
  hasMore: boolean;
  loading: boolean;
  error: string;
  /** Loads the next page now (the "Meer laden" fallback button and retry); ignored while a request is in flight. */
  loadMore: () => void;
  /** Callback ref for an element near the end of the list: it loads the next page when it comes within ~400px. */
  setSentinel: (node: HTMLDivElement | null) => void;
}

interface Extra<T> {
  source: unknown;
  items: T[];
  hasMore: boolean | null;
  loading: boolean;
  error: string;
}

const ROOT_MARGIN = "400px 0px";

function fresh<T>(source: unknown): Extra<T> {
  return { source, items: [], hasMore: null, loading: false, error: "" };
}

function scrollParent(node: HTMLElement): HTMLElement | null {
  for (let parent = node.parentElement; parent; parent = parent.parentElement) {
    const { overflowY } = getComputedStyle(parent);
    if (overflowY === "auto" || overflowY === "scroll") return parent;
  }
  return null;
}

/**
 * Loads more pages after a first page the caller already has. `source` is the first page itself (or anything that
 * changes with it): a new value drops the extra pages, and responses for an older source are ignored.
 */
export function useInfiniteList<T>({
  source,
  first,
  firstHasMore,
  loadPage,
  keyOf,
  memoryKey,
}: {
  source: unknown;
  first: T[];
  firstHasMore: boolean;
  loadPage: (offset: number) => Promise<Page<T>>;
  keyOf: (item: T) => string;
  /** Keeps the extra pages across remounts while `source` stays the same object (see `screen-memory.ts`). */
  memoryKey?: string;
}): InfiniteList<T> {
  const [state, setState] = useState<Extra<T>>(() => {
    const kept = memoryKey ? recall<Extra<T>>(memoryKey) : undefined;
    // After a new page load the kept source is a copy, so its content decides.
    return kept && sameOrNext(source, kept.source) === source ? { ...kept, source, loading: false, error: "" } : fresh(source);
  });
  const current = state.source === source ? state : fresh<T>(source);
  const hasMore = current.hasMore ?? firstHasMore;
  const offset = first.length + current.items.length;
  const items = useMemo(() => appendUnique(first, current.items, keyOf), [first, current.items, keyOf]);
  const inflight = useRef<unknown>(null);
  const [sentinel, setSentinel] = useState<HTMLDivElement | null>(null);
  const latest = useRef({ source, offset, hasMore, loadPage });

  useEffect(() => {
    latest.current = { source, offset, hasMore, loadPage };
  });

  useEffect(() => {
    if (memoryKey && state.source === source && !state.loading) remember(memoryKey, state);
  }, [memoryKey, state, source]);

  const loadMore = useCallback(() => {
    const { source: requested, offset: from, hasMore: more, loadPage: load } = latest.current;
    if (!more || inflight.current === requested) return;
    inflight.current = requested;
    setState((value) => ({ ...(value.source === requested ? value : fresh<T>(requested)), loading: true, error: "" }));
    load(from).then(
      (page) => {
        if (inflight.current === requested) inflight.current = null;
        setState((value) =>
          value.source === requested
            ? { ...value, items: [...value.items, ...page.items], hasMore: page.hasMore, loading: false }
            : value,
        );
      },
      (error: unknown) => {
        if (inflight.current === requested) inflight.current = null;
        setState((value) =>
          value.source === requested
            ? { ...value, loading: false, error: apiErrorMessage(error, "movies.failed") }
            : value,
        );
      },
    );
  }, []);

  const auto = canLoadMore({ hasMore, loading: current.loading, error: current.error });
  useEffect(() => {
    const node = sentinel;
    if (!auto || !node || typeof IntersectionObserver === "undefined") return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) loadMore();
      },
      { root: scrollParent(node), rootMargin: ROOT_MARGIN },
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [auto, sentinel, items.length, source, loadMore]);

  return { items, hasMore, loading: current.loading, error: current.error, loadMore, setSentinel };
}
