"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { formatRuntime } from "@backend/shared/movies";
import type { MovieDetail, MovieEntryState } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { genreYearLine, isLatinScript, languageName } from "../../detail-format";
import { DetailHistory } from "../../detail-history";
import { DetailMatch } from "../../detail-match";
import { DetailRating } from "../../detail-rating";
import { DetailStreaming } from "../../detail-streaming";
import { HeartIcon } from "../../heart-icon";
import { LogSheet } from "../../log-sheet";
import { MovieArt } from "../../movie-art";
import { Action, Notice, cx } from "../../ui";
import { usePress } from "../../use-press";

export interface MovieDetailClientProps {
  /** Server-fetched detail; the client refetches `/movies/movie/:tconst` after its own mutations. */
  movie: MovieDetail;
}

type Busy = "watchlist" | "dismiss" | "rating" | "favourite" | null;

export function MovieDetailClient({ movie: initial }: MovieDetailClientProps) {
  const router = useRouter();
  const [movie, setMovie] = useState(initial);
  const [busy, setBusy] = useState<Busy>(null);
  const [error, setError] = useState("");
  const [logOpen, setLogOpen] = useState(false);
  const entry = movie.entry;
  const watched = (entry?.watches.length ?? 0) > 0;
  const onWatchlist = entry?.onWatchlist ?? false;
  const dismissed = entry?.dismissed ?? false;
  const favourite = entry?.favourite ?? false;

  const refresh = useCallback(async () => {
    try {
      setMovie(await moviesApi.movie(movie.tconst));
    } catch {
      return;
    }
  }, [movie.tconst]);

  const applyEntry = useCallback(
    (next: MovieEntryState | null) => {
      setMovie((current) => ({ ...current, entry: next }));
      void refresh();
    },
    [refresh],
  );

  // A Back/Forward navigation can restore a cached payload: refresh once on mount so earlier mutations show.
  useEffect(() => {
    void Promise.resolve().then(refresh);
  }, [refresh]);

  const mutate = async (kind: Exclude<Busy, null>, action: () => Promise<MovieEntryState | null>) => {
    setBusy(kind);
    setError("");
    try {
      applyEntry(await action());
    } catch (err) {
      setError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy(null);
    }
  };

  const toggleWatchlist = () =>
    mutate("watchlist", () => moviesApi.updateEntry(movie.tconst, { onWatchlist: !onWatchlist }));
  const toggleDismiss = () =>
    mutate("dismiss", async () =>
      dismissed ? (await moviesApi.undismiss(movie.tconst)).entry : moviesApi.dismiss(movie.tconst),
    );
  const toggleFavourite = async () => {
    if (busy === "favourite" || !entry) return;
    const next = !favourite;
    const previous = entry;
    setMovie((current) => (current.entry ? { ...current, entry: { ...current.entry, favourite: next } } : current));
    setBusy("favourite");
    setError("");
    try {
      const state = next ? await moviesApi.favourite(movie.tconst) : (await moviesApi.unfavourite(movie.tconst)).entry;
      setMovie((current) => ({ ...current, entry: state }));
    } catch (err) {
      setMovie((current) => ({ ...current, entry: previous }));
      setError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy(null);
    }
  };
  const rate = (rating: number | null) => mutate("rating", () => moviesApi.updateEntry(movie.tconst, { rating }));

  const goBack = () => {
    if (window.history.length > 1) router.back();
    else router.push("/movies");
  };

  const chips = [
    formatRuntime(movie.runtime),
    movie.directors[0],
    languageName(movie.language),
    movie.imdbRating !== null ? t("movies.detail.imdb", { rating: movie.imdbRating.toFixed(1).replace(".", ",") }) : "",
  ].filter((chip): chip is string => Boolean(chip));
  const showOriginal = movie.originalTitle && movie.originalTitle !== movie.title;

  return (
    <div className="flex flex-col">
      <div className="relative">
        <MovieArt movie={movie} variant="banner" className="h-[340px] w-full lg:h-[420px] lg:rounded-mov-card" />
        <div aria-hidden="true" className="absolute inset-x-0 bottom-0 h-36 bg-linear-to-b from-transparent to-mov-bg lg:hidden" />
        <div className="absolute inset-x-0 top-0 flex justify-between px-5 pt-[calc(16px+env(safe-area-inset-top))] lg:px-5 lg:pt-5">
          <OverlayButton label={t("movies.detail.back")} onClick={goBack}>
            <path d="M15 5l-7 7 7 7" stroke="currentColor" strokeWidth="2.4" fill="none" strokeLinecap="round" strokeLinejoin="round" />
          </OverlayButton>
          {watched ? (
            <FavouriteButton on={favourite} onToggle={() => void toggleFavourite()} />
          ) : (
            <OverlayButton
              label={t(dismissed ? "movies.detail.undismiss" : "movies.detail.dismiss")}
              pressed={dismissed}
              disabled={busy === "dismiss"}
              onClick={() => void toggleDismiss()}
            >
              <circle cx="12" cy="12" r="9" fill="currentColor" opacity=".4" />
              {dismissed ? (
                <path d="M8 12.5l2.8 2.8L16 9.8" stroke="currentColor" strokeWidth="2.2" fill="none" strokeLinecap="round" strokeLinejoin="round" />
              ) : (
                <path d="M9 9l6 6M15 9l-6 6" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" />
              )}
            </OverlayButton>
          )}
        </div>
      </div>

      <div className="relative -mt-14 grid gap-5 px-5 lg:mt-8 lg:grid-cols-[minmax(0,1fr)_360px] lg:items-start lg:gap-10 lg:px-0">
        <div className="flex min-w-0 flex-col gap-5">
          <header className="animate-mov-rise flex flex-col gap-3">
            {genreYearLine(movie.genres, movie.year) && (
              <span className="mov-eyebrow-sm text-mov-muted">{genreYearLine(movie.genres, movie.year)}</span>
            )}
            <div className="flex flex-col gap-1.5">
              <h1 className="font-mov-display text-[40px] leading-[1.02] font-bold tracking-[-0.02em] text-balance break-words text-mov-strong lg:text-[clamp(40px,4vw,56px)]">
                {movie.title}
              </h1>
              {showOriginal && (
                <p
                  lang={movie.language ?? undefined}
                  className={cx("text-mov-body text-mov-subtle", isLatinScript(movie.originalTitle) && "italic")}
                >
                  {movie.originalTitle}
                </p>
              )}
            </div>
            {chips.length > 0 && (
              <ul className="flex flex-wrap gap-2">
                {chips.map((chip) => (
                  <li key={chip} className="flex h-[30px] items-center rounded-full bg-mov-surface px-3 text-xs font-medium tabular-nums">
                    {chip}
                  </li>
                ))}
              </ul>
            )}
          </header>

          {dismissed && <Notice>{t("movies.detail.dismissed")}</Notice>}
          {error && <Notice error>{error}</Notice>}

          {movie.match && <DetailMatch match={movie.match} />}

          {movie.streaming && <DetailStreaming streaming={movie.streaming} />}

          <section className="animate-mov-rise flex flex-col gap-2.5 [animation-delay:120ms]">
            <h2 className="mov-eyebrow-sm text-mov-muted">{t("movies.detail.story")}</h2>
            <p className={cx("max-w-[68ch] text-mov-body", movie.overview ? "text-mov-fg" : "text-mov-muted")}>
              {movie.overview ?? t("movies.detail.storyMissing")}
            </p>
          </section>

          {movie.cast.length > 0 && <Credits title={t("movies.detail.cast")} names={movie.cast} />}
          {movie.writers.length > 0 && <Credits title={t("movies.detail.writers")} names={movie.writers} />}
        </div>

        <aside className="flex min-w-0 flex-col gap-5 lg:sticky lg:top-6">
          <div className="fixed inset-x-0 bottom-0 z-30 flex gap-2.5 bg-mov-bg px-5 pt-4 pb-[calc(20px+env(safe-area-inset-bottom))] shadow-[0_-20px_30px_var(--color-mov-bg)] lg:static lg:z-auto lg:bg-transparent lg:p-0 lg:shadow-none">
            <Action
              variant={onWatchlist ? "primary" : "secondary"}
              size="lg"
              aria-pressed={onWatchlist}
              disabled={busy === "watchlist"}
              onClick={() => void toggleWatchlist()}
              className="h-14 flex-1"
            >
              {t(onWatchlist ? "movies.detail.onWatchlist" : "movies.detail.watchlist")}
            </Action>
            <Action size="lg" onClick={() => setLogOpen(true)} className="h-14 flex-[1.3] bg-mov-light text-mov-light-ink">
              <svg viewBox="0 0 24 24" aria-hidden="true" className="size-5">
                <path d="M12 2.5l10 18H2z" fill="currentColor" opacity=".4" />
                <path d="M8.5 14.5l2.5 2.5 4.5-5" stroke="currentColor" strokeWidth="2.2" fill="none" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
              {t(watched ? "movies.detail.watchAgain" : "movies.detail.markWatched")}
            </Action>
          </div>
          {watched && entry && (
            <>
              <DetailRating rating={entry.rating} busy={busy === "rating"} onChange={(value) => void rate(value)} />
              <DetailHistory watches={entry.watches} onChanged={applyEntry} />
            </>
          )}
        </aside>
      </div>

      <LogSheet
        open={logOpen}
        onClose={() => setLogOpen(false)}
        movie={movie}
        favourite={favourite}
        onLogged={(state) => applyEntry(state)}
      />
    </div>
  );
}

function OverlayButton({
  label,
  pressed,
  disabled,
  onClick,
  children,
}: {
  label: string;
  pressed?: boolean;
  disabled?: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      aria-pressed={pressed}
      disabled={disabled}
      onClick={onClick}
      {...press}
      className="mov-press mov-focus flex size-11 cursor-pointer items-center justify-center rounded-full bg-mov-art-chip text-mov-fg backdrop-blur-sm disabled:cursor-wait disabled:opacity-60"
    >
      <svg viewBox="0 0 24 24" aria-hidden="true" className="size-5">
        {children}
      </svg>
    </button>
  );
}

function FavouriteButton({ on, onToggle }: { on: boolean; onToggle: () => void }) {
  const press = usePress();
  return (
    <button
      type="button"
      aria-pressed={on}
      aria-label={t("movies.favourite.label")}
      title={t("movies.favourite.label")}
      onClick={onToggle}
      {...press}
      className={cx(
        "mov-press mov-focus flex size-11 cursor-pointer items-center justify-center rounded-full bg-mov-art-chip backdrop-blur-sm",
        on ? "text-mov-art-pink" : "text-mov-fg",
      )}
    >
      <HeartIcon filled={on} className="size-[22px]" />
    </button>
  );
}

function Credits({ title, names }: { title: string; names: string[] }) {
  return (
    <section className="flex flex-col gap-2.5">
      <h2 className="mov-eyebrow-sm text-mov-muted">{title}</h2>
      <ul className="flex flex-wrap gap-2">
        {names.map((name) => (
          <li key={name} className="rounded-full bg-mov-surface px-3.5 py-2 text-mov-meta font-medium text-mov-soft">
            {name}
          </li>
        ))}
      </ul>
    </section>
  );
}
