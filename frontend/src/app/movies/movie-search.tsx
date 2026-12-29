"use client";

import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import Link from "next/link";
import { Bookmark, BookmarkCheck, Check, Search, X } from "lucide-react";
import type { MovieSearchPage, MovieSearchResult } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { isLatinScript } from "./detail-format";
import { LoadMore } from "./load-more";
import { MovieArt } from "./movie-art";
import { recHref } from "./rec-shared";
import { SEARCH_DEBOUNCE_MS, searchQuery } from "./search-query";
import { Notice, cx, inputClass } from "./ui";
import { useInfiniteList } from "./use-infinite-list";
import { mergePress, usePress } from "@/components/motion/use-press";

/** Per tconst, the state a result changed to elsewhere (a watch logged from this search); it wins over the row's own. */
export type SearchRowUpdates = Record<string, Pick<MovieSearchResult, "watched" | "onWatchlist" | "favourite">>;

export interface MovieSearchProps {
  /** "Gezien" on a result: the sheet shows the log form for that movie. */
  onLog: (movie: MovieSearchResult) => void;
  /** Called after a watchlist change, so the shell refreshes counts and lists. */
  onChanged?: () => void;
  updates?: SearchRowUpdates;
}

type SearchState =
  | { kind: "idle" }
  | { kind: "loading"; q: string }
  | { kind: "done"; q: string; page: MovieSearchPage }
  | { kind: "error"; q: string; message: string };

const SEARCH_LIMIT = 12;
const noResults: MovieSearchResult[] = [];
const resultKey = (movie: MovieSearchResult) => movie.tconst;

/** The one search UI: debounced field over `/movies/search`, rows with a Watchlist toggle and "Gezien", more on scroll. */
export function MovieSearch({ onLog, onChanged, updates }: MovieSearchProps) {
  const [text, setText] = useState("");
  const [state, setState] = useState<SearchState>({ kind: "idle" });
  const [watchlist, setWatchlist] = useState<Record<string, boolean>>({});
  const [busy, setBusy] = useState<Record<string, boolean>>({});
  const [actionError, setActionError] = useState("");
  const input = useRef<HTMLInputElement>(null);
  const q = searchQuery(text);

  useEffect(() => {
    input.current?.focus({ preventScroll: true });
  }, []);

  useEffect(() => {
    if (!q) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      setState({ kind: "loading", q });
      moviesApi
        .search(q, SEARCH_LIMIT)
        .then((page) => {
          if (!cancelled) setState({ kind: "done", q, page });
        })
        .catch((error: unknown) => {
          if (!cancelled) setState({ kind: "error", q, message: apiErrorMessage(error, "movies.failed") });
        });
    }, SEARCH_DEBOUNCE_MS);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [q]);

  const current = q && state.kind === "done" && state.q === q ? state.page : null;
  const loadPage = useCallback((offset: number) => moviesApi.search(q, SEARCH_LIMIT, offset), [q]);
  const list = useInfiniteList({
    source: current,
    first: current?.items ?? noResults,
    firstHasMore: current?.hasMore ?? false,
    loadPage,
    keyOf: resultKey,
  });
  const results = current ? list.items : noResults;
  const shown = (movie: MovieSearchResult): MovieSearchResult => {
    const update = updates?.[movie.tconst];
    return update ? { ...movie, ...update } : movie;
  };

  async function toggleWatchlist(movie: MovieSearchResult) {
    const { tconst } = movie;
    if (busy[tconst]) return;
    const next = !(watchlist[tconst] ?? movie.onWatchlist);
    setWatchlist((value) => ({ ...value, [tconst]: next }));
    setBusy((value) => ({ ...value, [tconst]: true }));
    setActionError("");
    try {
      const entry = await moviesApi.updateEntry(tconst, { onWatchlist: next });
      setWatchlist((value) => ({ ...value, [tconst]: entry.onWatchlist }));
      onChanged?.();
    } catch (err) {
      setWatchlist((value) => ({ ...value, [tconst]: !next }));
      setActionError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy((value) => ({ ...value, [tconst]: false }));
    }
  }

  const clear = () => {
    setText("");
    setState({ kind: "idle" });
    input.current?.focus();
  };

  const submit = (event: FormEvent) => {
    event.preventDefault();
    input.current?.blur();
  };

  return (
    <div className="flex flex-col gap-4">
      <form role="search" onSubmit={submit} className="relative block">
        <label>
          <span className="sr-only">{t("movies.search.label")}</span>
          <Search aria-hidden="true" className="pointer-events-none absolute top-1/2 left-4 size-5 -translate-y-1/2 text-mov-muted" />
          <input
            ref={input}
            type="search"
            autoComplete="off"
            enterKeyHint="search"
            spellCheck={false}
            value={text}
            maxLength={100}
            placeholder={t("movies.search.placeholder")}
            onChange={(event) => setText(event.target.value)}
            className={cx(inputClass, "h-14 pr-14 pl-12 [&::-webkit-search-cancel-button]:hidden")}
          />
        </label>
        {text && (
          <button
            type="button"
            onClick={clear}
            aria-label={t("movies.search.clear")}
            className="mov-focus absolute top-1/2 right-1.5 flex size-11 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full text-mov-muted hover:text-mov-fg"
          >
            <X aria-hidden="true" className="size-5" />
          </button>
        )}
      </form>

      <SearchStatus q={q} state={state} count={results.length} more={list.hasMore} />
      {actionError && <Notice error>{actionError}</Notice>}

      {results.length > 0 && (
        <ul aria-label={t("movies.search.results")} className="flex flex-col gap-1.5">
          {results.map(shown).map((movie) => (
            <SearchRow
              key={movie.tconst}
              movie={movie}
              onWatchlist={updates?.[movie.tconst]?.onWatchlist ?? watchlist[movie.tconst] ?? movie.onWatchlist}
              busy={Boolean(busy[movie.tconst])}
              onToggleWatchlist={() => void toggleWatchlist(movie)}
              onLog={() => onLog(movie)}
            />
          ))}
        </ul>
      )}
      {current && <LoadMore list={list} />}
    </div>
  );
}

function SearchStatus({ q, state, count, more }: { q: string; state: SearchState; count: number; more: boolean }) {
  let message = "";
  let error = false;
  if (!q) message = t("movies.search.hint");
  else if (state.kind === "error" && state.q === q) {
    message = state.message;
    error = true;
  } else if (state.kind !== "done" || state.q !== q) message = t("movies.search.loading");
  else if (count === 0) message = t("movies.search.empty", { q });
  const live = q && state.kind === "done" && state.q === q && count > 0;
  let announcement = "";
  if (live) {
    if (more) announcement = t("movies.search.countMore", { count: String(count) });
    else announcement = count === 1 ? t("movies.search.countOne") : t("movies.search.count", { count: String(count) });
  }
  return (
    <>
      <p role="status" className="sr-only">
        {announcement}
      </p>
      {message && (
        <p role={error ? "alert" : undefined} className={cx("px-1 text-mov-meta", error ? "text-mov-danger" : "text-mov-muted")}>
          {message}
        </p>
      )}
    </>
  );
}

function SearchRow({
  movie,
  onWatchlist,
  busy,
  onToggleWatchlist,
  onLog,
}: {
  movie: MovieSearchResult;
  onWatchlist: boolean;
  busy: boolean;
  onToggleWatchlist: () => void;
  onLog: () => void;
}) {
  const meta = [movie.year, movie.directors[0]].filter(Boolean).join(" · ");
  const showOriginal = movie.originalTitle && movie.originalTitle !== movie.title;
  const named = movie.year ? `${movie.title} (${movie.year})` : movie.title;
  return (
    <li data-tconst={movie.tconst} className="flex min-h-[76px] items-center gap-2 rounded-mov-tile py-1.5 pr-1 pl-1.5 transition-colors hover:bg-mov-raised/60">
      <Link href={recHref(movie.tconst)} className="mov-focus flex min-w-0 flex-1 items-center gap-3 rounded-mov-tile">
        <MovieArt movie={movie} className="h-[60px] w-[42px] rounded-[10px]" />
        <span className="flex min-w-0 flex-1 flex-col gap-0.5">
          <span className="truncate text-mov-body font-semibold text-mov-fg">{movie.title}</span>
          {showOriginal && (
            <span className={cx("truncate text-mov-meta text-mov-subtle", isLatinScript(movie.originalTitle) && "italic")}>
              {movie.originalTitle}
            </span>
          )}
          {meta && <span className="truncate text-mov-meta text-mov-muted">{meta}</span>}
          {(movie.watched || onWatchlist) && (
            <span className="mt-0.5 flex gap-1.5">
              {movie.watched && <Badge tone="accent">{t("movies.badge.watched")}</Badge>}
              {onWatchlist && <Badge tone="muted">{t("movies.badge.watchlist")}</Badge>}
            </span>
          )}
        </span>
      </Link>
      <RowAction
        label={t(
          movie.watched
            ? "movies.search.alreadyWatched"
            : onWatchlist
              ? "movies.search.removeWatchlist"
              : "movies.search.addWatchlist",
          { title: named },
        )}
        text={t("movies.search.watchlist")}
        pressed={movie.watched ? undefined : onWatchlist}
        disabled={movie.watched || busy}
        onClick={onToggleWatchlist}
        className={onWatchlist ? "text-mov-accent" : "text-mov-subtle"}
      >
        {onWatchlist ? (
          <BookmarkCheck className="size-5" strokeWidth={2.3} aria-hidden="true" />
        ) : (
          <Bookmark className="size-5" strokeWidth={2.3} aria-hidden="true" />
        )}
      </RowAction>
      <RowAction
        label={t("movies.search.logWatched", { title: named })}
        text={t("movies.search.watched")}
        onClick={onLog}
        className="text-mov-accent"
      >
        <Check className="size-5" strokeWidth={2.6} aria-hidden="true" />
      </RowAction>
    </li>
  );
}

/** 44px action: icon only on narrow screens, icon and text from 640px. */
function RowAction({
  label,
  text,
  pressed,
  disabled = false,
  onClick,
  className,
  children,
}: {
  label: string;
  text: string;
  pressed?: boolean;
  disabled?: boolean;
  onClick: () => void;
  className: string;
  children: ReactNode;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={label}
      aria-pressed={pressed}
      disabled={disabled}
      onClick={onClick}
      {...mergePress(press, {})}
      className={cx(
        "mov-press mov-focus flex h-11 min-w-11 shrink-0 cursor-pointer items-center justify-center gap-1.5 rounded-full bg-mov-raised text-sm font-semibold disabled:cursor-not-allowed disabled:opacity-35 sm:px-4",
        className,
      )}
    >
      {children}
      <span aria-hidden="true" className="hidden text-mov-fg sm:inline">
        {text}
      </span>
    </button>
  );
}

function Badge({ tone, children }: { tone: "accent" | "muted"; children: string }) {
  return (
    <span
      className={cx(
        "rounded-full px-2 py-[3px] text-[11px] leading-none font-semibold",
        tone === "accent" ? "bg-mov-accent/15 text-mov-accent" : "bg-mov-bg text-mov-subtle",
      )}
    >
      {children}
    </span>
  );
}
