"use client";

import { useCallback, useState } from "react";
import Link from "next/link";
import type { MovieFavourite } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { HeartIcon } from "./heart-icon";
import { filmCount, movieMeta } from "./library-format";
import { useLibraryQuery } from "./library-query";
import { MovieArt } from "./movie-art";
import { RatingDots } from "./rating-dots";
import { recHref } from "./rec-shared";
import type { MoviesScreenProps } from "./screen-types";
import { Action, EmptyNote, Notice, RoundButton, ScreenHeader, cx, panel } from "./ui";

const ROW_LIMIT = 12;

/** "Favorieten" on Gezien: a horizontal row of posters; "Alles" opens the Favorieten tab. */
export function FavouritesRow({
  items,
  error,
  onAll,
}: {
  items: MovieFavourite[] | null;
  error: string;
  onAll: () => void;
}) {
  const count = items?.length ?? 0;
  return (
    <section aria-labelledby="gezien-favourites" className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-3">
        <h2 id="gezien-favourites" className="flex items-baseline gap-2.5 font-mov-display text-mov-step text-mov-fg">
          {t("movies.favourites.title")}
          {count > 0 && <span className="mov-num text-mov-meta text-mov-muted">{count}</span>}
        </h2>
        {count > 0 && (
          <Action variant="ghost" size="sm" onClick={onAll} className="-mr-2 px-3">
            {t("movies.favourites.all")}
          </Action>
        )}
      </div>
      {error && <Notice error>{error}</Notice>}
      {items === null ? (
        !error && <div aria-hidden="true" className="h-[196px] animate-pulse rounded-mov-card bg-mov-surface" />
      ) : count === 0 ? (
        <p className="flex items-center gap-3 rounded-mov-card bg-mov-surface px-4 py-3.5 text-sm text-mov-muted">
          <HeartIcon filled={false} className="size-5 text-mov-art-pink" />
          {t("movies.favourites.empty")}
        </p>
      ) : (
        <ul className="-mx-5 flex snap-x scroll-px-5 gap-3 overflow-x-auto px-5 pb-1 [scrollbar-width:none] lg:mx-0 lg:scroll-px-0 lg:px-0">
          {items.slice(0, ROW_LIMIT).map((movie) => (
            <li key={movie.tconst} className="w-[112px] shrink-0 snap-start lg:w-[128px]">
              <Link href={recHref(movie.tconst)} className="mov-focus mov-press flex flex-col gap-2 rounded-mov-tile">
                <MovieArt movie={movie} className="aspect-[2/3] w-full rounded-mov-tile" />
                <span className="line-clamp-2 px-0.5 text-sm leading-tight font-semibold text-mov-fg">{movie.title}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** Favorieten tab: every favourite, newest first, with a link to the detail page and an unfavourite action. */
export function Favorieten({ status, revision, onChanged, openLog, openSearch, goTo }: MoviesScreenProps) {
  const load = useCallback(() => moviesApi.favourites(), []);
  const { data, error, loading, setData } = useLibraryQuery(load, revision, "favorieten");
  const [busy, setBusy] = useState<string | null>(null);
  const [actionError, setActionError] = useState("");
  const count = data ? data.length : status.counts.favourites;

  async function unfavourite(movie: MovieFavourite) {
    setBusy(movie.tconst);
    setActionError("");
    try {
      await moviesApi.unfavourite(movie.tconst);
      setData((current) => current?.filter((item) => item.tconst !== movie.tconst) ?? current);
      onChanged();
    } catch (err) {
      setActionError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy(null);
    }
  }

  return (
    <div className="flex flex-col gap-6">
      <ScreenHeader
        eyebrow={t("movies.favourites.title")}
        title={filmCount(count)}
        meta={t("movies.favourites.caption")}
        onLog={() => openLog()}
        onSearch={openSearch}
      />
      {error && <Notice error>{error}</Notice>}
      {actionError && <Notice error>{actionError}</Notice>}
      {loading ? (
        <p className="text-mov-body text-mov-muted">{t("movies.loading")}</p>
      ) : data && data.length === 0 ? (
        <div className={cx(panel, "flex flex-col items-center gap-2 text-center")}>
          <HeartIcon filled={false} className="mt-4 size-8 text-mov-art-pink" />
          <EmptyNote>{t("movies.favourites.empty")}</EmptyNote>
          <Action variant="secondary" onClick={() => goTo("gezien")}>
            {t("movies.favourites.emptyAction")}
          </Action>
        </div>
      ) : (
        <ul className="grid grid-cols-1 gap-3 lg:grid-cols-2">
          {(data ?? []).map((movie, index) => (
            <li key={movie.tconst} style={{ animationDelay: `${Math.min(index, 10) * 50}ms` }} className="animate-mov-row">
              <FavouriteRow
                movie={movie}
                busy={busy === movie.tconst}
                onUnfavourite={() => void unfavourite(movie)}
              />
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function FavouriteRow({
  movie,
  busy,
  onUnfavourite,
}: {
  movie: MovieFavourite;
  busy: boolean;
  onUnfavourite: () => void;
}) {
  const meta = movieMeta(movie);
  return (
    <div className="flex items-center gap-2.5 rounded-mov-card bg-mov-surface p-2.5">
      <Link href={recHref(movie.tconst)} className="mov-focus flex min-w-0 flex-1 items-center gap-3 rounded-mov-tile">
        <MovieArt movie={movie} className="h-[74px] w-[52px] rounded-[12px]" />
        <span className="flex min-w-0 flex-1 flex-col gap-[5px]">
          <span className="truncate text-mov-body leading-tight font-semibold text-mov-fg">{movie.title}</span>
          {meta && <span className="text-xs text-mov-muted tabular-nums">{meta}</span>}
          <RatingDots rating={movie.rating} />
        </span>
      </Link>
      <RoundButton
        label={t("movies.favourites.removeLabel", { title: movie.title })}
        size="sm"
        tone="raised"
        disabled={busy}
        onClick={onUnfavourite}
        className="text-mov-art-pink!"
      >
        <HeartIcon filled className="size-5" />
      </RoundButton>
    </div>
  );
}
