"use client";

import { t } from "@/lib/lang";
import type { InfiniteList } from "./use-infinite-list";
import { Action, Notice } from "./ui";

/** End of an infinite list: the scroll sentinel, a quiet loading row, errors with retry, and a keyboard fallback. */
export function LoadMore<T>({ list }: { list: InfiniteList<T> }) {
  const { hasMore, loading, error, loadMore, setSentinel } = list;
  if (!hasMore) return null;
  return (
    <div className="flex flex-col items-center gap-2">
      <div ref={setSentinel} aria-hidden="true" className="h-px w-full" />
      <p role="status" className="text-mov-meta text-mov-muted">
        {loading ? t("movies.loadingMore") : ""}
      </p>
      {error && (
        <Notice error>
          {error}{" "}
          <button type="button" onClick={loadMore} className="mov-focus cursor-pointer font-semibold underline">
            {t("movies.retry")}
          </button>
        </Notice>
      )}
      {!loading && !error && (
        <Action variant="secondary" size="sm" onClick={loadMore} className="sr-only focus:not-sr-only">
          {t("movies.loadMore")}
        </Action>
      )}
    </div>
  );
}
