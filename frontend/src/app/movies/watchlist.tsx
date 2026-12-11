"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { Check, Trash2 } from "lucide-react";
import { formatRuntime, WATCHLIST_SORTS, type WatchlistSort } from "@backend/shared/movies";
import type { WatchlistItem } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { filmCount, movieMeta } from "./library-format";
import { useLibraryQuery } from "./library-query";
import { MovieArt } from "./movie-art";
import type { MoviesScreenProps } from "./screen-types";
import { Segmented } from "./segmented";
import { SwipeRow } from "./swipe-row";
import { Action, EmptyNote, Notice, RoundButton, ScreenHeader, cx, panel } from "./ui";

const UNDO_MS = 6000;

const sortLabels: Record<WatchlistSort, { label: string; full: string }> = {
  added: { label: "movies.watchlist.sort.added", full: "movies.watchlist.sort.addedFull" },
  match: { label: "movies.watchlist.sort.match", full: "movies.watchlist.sort.matchFull" },
  runtime: { label: "movies.watchlist.sort.runtime", full: "movies.watchlist.sort.runtimeFull" },
};

/** Watchlist: count + total runtime, sort (Toegevoegd / Match / Duur), swipeable rows with explicit buttons. */
export function Watchlist({ status, revision, onChanged, openLog, openSearch, goTo }: MoviesScreenProps) {
  const [sort, setSort] = useState<WatchlistSort>("added");
  const load = useCallback(() => moviesApi.watchlist(sort), [sort]);
  const { data, error, loading, setData } = useLibraryQuery(load, revision, `watchlist.${sort}`);
  const [removed, setRemoved] = useState<WatchlistItem | null>(null);
  const [actionError, setActionError] = useState("");
  const pending = useRef<{ item: WatchlistItem; timer: ReturnType<typeof setTimeout> } | null>(null);
  const onChangedRef = useRef(onChanged);
  const setDataRef = useRef(setData);

  useEffect(() => {
    onChangedRef.current = onChanged;
    setDataRef.current = setData;
  });

  // The removal is only sent once the undo window has passed (or the screen goes away), so undo keeps the position.
  const commit = useCallback(() => {
    const current = pending.current;
    if (!current) return;
    pending.current = null;
    clearTimeout(current.timer);
    const { item } = current;
    setDataRef.current((data) =>
      data
        ? {
            items: data.items.filter((entry) => entry.tconst !== item.tconst),
            totalRuntime: data.totalRuntime - (item.runtime ?? 0),
          }
        : data,
    );
    setRemoved((value) => (value?.tconst === item.tconst ? null : value));
    moviesApi.updateEntry(item.tconst, { onWatchlist: false }).then(
      () => onChangedRef.current(),
      (err: unknown) => {
        setActionError(apiErrorMessage(err, "movies.failed"));
        onChangedRef.current();
      },
    );
  }, []);

  useEffect(() => {
    window.addEventListener("pagehide", commit);
    return () => {
      window.removeEventListener("pagehide", commit);
      commit();
    };
  }, [commit]);

  function remove(item: WatchlistItem) {
    commit();
    setActionError("");
    setRemoved(item);
    pending.current = { item, timer: setTimeout(commit, UNDO_MS) };
  }

  function undo() {
    if (pending.current) clearTimeout(pending.current.timer);
    pending.current = null;
    setRemoved(null);
  }

  const hidden = removed?.tconst;
  const items = (data?.items ?? []).filter((item) => item.tconst !== hidden);
  const totalRuntime = data
    ? data.totalRuntime - (data.items.find((item) => item.tconst === hidden)?.runtime ?? 0)
    : 0;
  const count = data ? items.length : status.counts.watchlist;
  return (
    <div className="flex flex-col gap-6">
      <ScreenHeader
        eyebrow={t("movies.watchlist.eyebrow")}
        title={filmCount(count)}
        meta={totalRuntime > 0 ? t("movies.watchlist.saved", { runtime: formatRuntime(totalRuntime) }) : undefined}
        onLog={() => openLog()}
        onSearch={openSearch}
      />

      <Segmented
        label={t("movies.watchlist.sort")}
        tone="neutral"
        value={sort}
        onChange={setSort}
        options={WATCHLIST_SORTS.map((value) => ({
          value,
          label: t(sortLabels[value].label),
          fullLabel: t(sortLabels[value].full),
        }))}
        className="lg:max-w-[420px]"
      />

      {error && <Notice error>{error}</Notice>}
      {actionError && <Notice error>{actionError}</Notice>}
      {removed && (
        <div role="status" className="flex items-center justify-between gap-3 rounded-mov-tile bg-mov-raised py-1.5 pr-1.5 pl-4">
          <span className="min-w-0 truncate text-sm text-mov-soft">
            {t("movies.watchlist.removed", { title: removed.title })}
          </span>
          <Action variant="ghost" size="sm" onClick={undo} className="text-mov-accent! hover:text-mov-accent!">
            {t("movies.watchlist.undo")}
          </Action>
        </div>
      )}

      {loading ? (
        <p className="text-mov-body text-mov-muted">{t("movies.loading")}</p>
      ) : data && items.length === 0 ? (
        <div className={cx(panel, "flex flex-col items-center gap-2 text-center")}>
          <EmptyNote>{t("movies.watchlist.empty")}</EmptyNote>
          <Action variant="secondary" onClick={() => goTo("voor-jou")}>
            {t("movies.watchlist.emptyAction")}
          </Action>
        </div>
      ) : (
        <>
          <ul className="grid grid-cols-1 gap-3 lg:grid-cols-2">
            {items.map((item, index) => (
              <li
                key={item.tconst}
                style={{ animationDelay: `${Math.min(index, 10) * 50}ms` }}
                className="animate-mov-row"
              >
                <WatchlistRow item={item} onRemove={() => remove(item)} onWatched={() => openLog(item)} />
              </li>
            ))}
          </ul>
          {items.length > 0 && (
            <p className="text-center text-xs text-mov-muted lg:hidden">{t("movies.watchlist.swipeHint")}</p>
          )}
        </>
      )}
    </div>
  );
}

function WatchlistRow({
  item,
  onRemove,
  onWatched,
}: {
  item: WatchlistItem;
  onRemove: () => void;
  onWatched: () => void;
}) {
  const meta = movieMeta(item);
  return (
    <SwipeRow
      onSwipeLeft={onRemove}
      onSwipeRight={onWatched}
      leftLabel={t("movies.watchlist.remove")}
      rightLabel={t("movies.watchlist.markWatched")}
    >
      <div className="flex items-center gap-2.5 rounded-mov-card bg-mov-surface p-2.5">
        <Link
          href={`/movies/movie/${item.tconst}`}
          className="mov-focus flex min-w-0 flex-1 items-center gap-3 rounded-mov-tile"
        >
          <MovieArt movie={item} className="h-[74px] w-[52px] rounded-[12px]" />
          <span className="flex min-w-0 flex-1 flex-col gap-[5px]">
            <span className="truncate text-mov-body leading-tight font-semibold text-mov-fg">{item.title}</span>
            {meta && <span className="text-xs text-mov-muted tabular-nums">{meta}</span>}
            {item.match !== null && (
              <span className="text-[10px] leading-[1.3] font-semibold tracking-[0.1em] text-mov-accent uppercase tabular-nums">
                {t("movies.watchlist.matchPercent", { n: String(item.match) })}
              </span>
            )}
          </span>
        </Link>
        <RoundButton
          label={t("movies.watchlist.removeLabel", { title: item.title })}
          size="sm"
          tone="surface"
          onClick={onRemove}
          className="text-mov-muted! hover:text-mov-danger!"
        >
          <Trash2 className="size-[18px]" aria-hidden="true" />
        </RoundButton>
        <RoundButton
          label={t("movies.watchlist.markWatchedLabel", { title: item.title })}
          size="sm"
          tone="raised"
          onClick={onWatched}
          className="text-mov-accent!"
        >
          <Check className="size-5" strokeWidth={2.6} aria-hidden="true" />
        </RoundButton>
      </div>
    </SwipeRow>
  );
}
