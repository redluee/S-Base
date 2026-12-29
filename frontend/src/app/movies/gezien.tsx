"use client";

import { useCallback, useState } from "react";
import Link from "next/link";
import { ChevronRight, EyeOff } from "lucide-react";
import { STATS_PERIODS, WATCHED_PAGE_SIZE, type StatsPeriod } from "@backend/shared/movies";
import type { MovieStats, WatchedItem } from "@backend/types/movies";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { FavouritesRow } from "./favourites";
import { HeartIcon } from "./heart-icon";
import { genreLabel } from "./library-genres";
import { dayMonth, filmCount, formatAverage, genreBars } from "./library-format";
import { RatingDots } from "./rating-dots";
import { staggerIndex } from "./infinite-list";
import { useLibraryQuery } from "./library-query";
import { LoadMore } from "./load-more";
import type { MoviesScreenProps } from "./screen-types";
import { Segmented } from "./segmented";
import { Action, EmptyNote, Notice, ScreenHeader, cx, panel } from "./ui";
import { useInfiniteList } from "./use-infinite-list";
import { Verborgen } from "./verborgen";

const noItems: WatchedItem[] = [];
const watchedKey = (item: WatchedItem) => item.tconst;
const loadWatchedPage = (offset: number) =>
  moviesApi
    .watched({ limit: WATCHED_PAGE_SIZE, offset })
    .then((page) => ({ items: page.items, hasMore: offset + page.items.length < page.total }));

const barColours = ["bg-mov-art-pink", "bg-mov-art-blue", "bg-mov-art-amber", "bg-mov-art-lime", "bg-mov-art-violet"];

/** Gezien: totals and stats, favourites row, "Per genre" bars (Jaar / Alles), "Recent gezien" (loads more on scroll), link to Verborgen. */
export function Gezien({ status, revision, onChanged, openLog, openSearch, goTo }: MoviesScreenProps) {
  const [period, setPeriod] = useState<StatsPeriod>("year");
  const loadStats = useCallback(() => moviesApi.stats(period), [period]);
  const stats = useLibraryQuery(loadStats, revision, `gezien.stats.${period}`);
  const loadWatched = useCallback(() => moviesApi.watched({ limit: WATCHED_PAGE_SIZE }), []);
  const watched = useLibraryQuery(loadWatched, revision, "gezien.watched");
  const loadFavourites = useCallback(() => moviesApi.favourites(), []);
  const favourites = useLibraryQuery(loadFavourites, revision, "gezien.favourites");
  const [hiddenOpen, setHiddenOpen] = useState(false);
  const recent = useInfiniteList({
    source: watched.data,
    first: watched.data?.items ?? noItems,
    firstHasMore: watched.data ? watched.data.items.length < watched.data.total : false,
    loadPage: loadWatchedPage,
    keyOf: watchedKey,
    memoryKey: "gezien.recent",
  });
  const { items } = recent;

  return (
    <div className="flex flex-col gap-6">
      <ScreenHeader
        eyebrow={t("movies.gezien.eyebrow")}
        title={filmCount(status.counts.watched)}
        meta={
          stats.data && stats.data.thisYear > 0 ? (
            <span className="font-semibold text-mov-accent">
              {t("movies.gezien.thisYear", { n: String(stats.data.thisYear) })}
            </span>
          ) : undefined
        }
        onLog={() => openLog()}
        onSearch={openSearch}
      />

      {(stats.error || watched.error) && <Notice error>{stats.error || watched.error}</Notice>}

      <FavouritesRow items={favourites.data} error={favourites.error} onAll={() => goTo("favorieten")} />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)] lg:items-start">
        <div className="flex flex-col gap-3">
          <StatTiles stats={stats.data} period={period} />
          <GenreChart stats={stats.data} period={period} onPeriod={setPeriod} />
          <button
            type="button"
            onClick={() => setHiddenOpen(true)}
            className="mov-focus flex min-h-16 cursor-pointer items-center gap-3.5 rounded-mov-card bg-mov-surface px-4 py-3 text-left"
          >
            <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-mov-raised text-mov-subtle">
              <EyeOff className="size-[18px]" aria-hidden="true" />
            </span>
            <span className="flex min-w-0 flex-1 flex-col gap-0.5">
              <span className="text-mov-body font-semibold text-mov-fg">{t("movies.gezien.hidden")}</span>
              <span className="text-xs text-mov-muted">{t("movies.gezien.hiddenHint")}</span>
            </span>
            <span className="mov-num text-mov-stat text-mov-subtle">{status.counts.hidden}</span>
            <ChevronRight className="size-5 text-mov-muted" aria-hidden="true" />
          </button>
        </div>

        <section className="flex flex-col gap-3" aria-labelledby="gezien-recent">
          <h2 id="gezien-recent" className="font-mov-display text-mov-step text-mov-fg">
            {t("movies.gezien.recent")}
          </h2>
          {watched.loading ? (
            <p className="text-mov-body text-mov-muted">{t("movies.loading")}</p>
          ) : items.length === 0 ? (
            <div className={cx(panel, "flex flex-col items-center gap-2 text-center")}>
              <EmptyNote>{t("movies.gezien.empty")}</EmptyNote>
              <Action variant="secondary" onClick={() => openLog()}>
                {t("movies.logMovie")}
              </Action>
            </div>
          ) : (
            <ul className="flex flex-col gap-2.5">
              {items.map((item, index) => (
                <li
                  key={item.tconst}
                  style={{ animationDelay: `${staggerIndex(index, WATCHED_PAGE_SIZE) * 50}ms` }}
                  className="animate-mov-row"
                >
                  <RecentRow item={item} />
                </li>
              ))}
            </ul>
          )}
          {!watched.loading && <LoadMore list={recent} />}
        </section>
      </div>

      <Verborgen open={hiddenOpen} onClose={() => setHiddenOpen(false)} onChanged={onChanged} />
    </div>
  );
}

function StatTiles({ stats, period }: { stats: MovieStats | null; period: StatsPeriod }) {
  const tile = "flex flex-col gap-2 rounded-mov-card bg-mov-surface p-4";
  return (
    <div className="grid grid-cols-2 gap-3">
      <div className={tile}>
        <span className="mov-num text-mov-figure text-mov-fg">
          {stats ? stats.hours : "–"}
          <span className="text-mov-step text-mov-muted"> {t("movies.gezien.hoursUnit")}</span>
        </span>
        <span className="mov-eyebrow-sm text-mov-muted">
          {t(period === "year" ? "movies.gezien.hoursYear" : "movies.gezien.hoursAll")}
        </span>
      </div>
      <div className={tile}>
        <span className="mov-num text-mov-figure text-mov-fg">
          {formatAverage(stats?.averageRating ?? null)}
          <span className="text-mov-step text-mov-muted"> /5</span>
        </span>
        <span className="mov-eyebrow-sm text-mov-muted">{t("movies.gezien.average")}</span>
      </div>
    </div>
  );
}

function GenreChart({
  stats,
  period,
  onPeriod,
}: {
  stats: MovieStats | null;
  period: StatsPeriod;
  onPeriod: (period: StatsPeriod) => void;
}) {
  const bars = genreBars(stats?.byGenre ?? []);
  const summary = bars.map((bar) => `${genreLabel(bar.genre)} ${bar.count}`).join(", ");
  return (
    <section className={cx(panel, "flex flex-col gap-[18px]")} aria-labelledby="gezien-genres">
      <div className="flex items-center justify-between gap-3">
        <h2 id="gezien-genres" className="font-mov-display text-mov-step text-mov-fg">
          {t("movies.gezien.byGenre")}
        </h2>
        <Segmented
          label={t("movies.gezien.period")}
          value={period}
          onChange={onPeriod}
          options={STATS_PERIODS.map((value) => ({ value, label: t(`movies.gezien.period.${value}`) }))}
          className="w-[150px]"
        />
      </div>
      {stats && bars.length === 0 ? (
        <p className="py-6 text-center text-sm text-mov-muted">{t("movies.gezien.noGenres")}</p>
      ) : (
        <div
          role="img"
          aria-label={t("movies.gezien.genreChart", { list: summary })}
          className="grid h-40 grid-cols-5 items-end gap-2.5"
        >
          {bars.map((bar, index) => (
            <div key={bar.genre} aria-hidden="true" className="flex h-full min-w-0 flex-col items-center justify-end gap-1.5">
              <span className="mov-num text-sm text-mov-fg">{bar.count}</span>
              <div className="flex h-[104px] w-full items-end">
                <div
                  style={{ height: `${bar.percent}%` }}
                  className={cx(
                    "w-full rounded-[12px] transition-[height] duration-800 ease-mov-bounce",
                    barColours[index % barColours.length],
                  )}
                />
              </div>
              <span className="w-full truncate text-center text-[9px] leading-none font-semibold tracking-[0.06em] text-mov-muted uppercase">
                {genreLabel(bar.genre)}
              </span>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}

function RecentRow({ item }: { item: WatchedItem }) {
  const date = dayMonth(item.lastWatchedOn);
  const genre = item.genres[0];
  return (
    <Link
      href={`/movies/movie/${item.tconst}`}
      className="mov-focus mov-press flex min-h-16 items-center gap-3 rounded-mov-card bg-mov-surface py-2.5 pr-4 pl-2"
    >
      <span className="flex w-11 shrink-0 flex-col items-center gap-[3px]">
        <span className="mov-num text-mov-stat leading-none text-mov-fg">{date ? date.day : "–"}</span>
        <span className="text-[10px] leading-none font-semibold tracking-[0.12em] text-mov-muted uppercase">
          {date ? date.month : t("movies.gezien.undated")}
        </span>
      </span>
      <span className="flex min-w-0 flex-1 flex-col gap-1.5">
        <span className="flex min-w-0 items-center gap-1.5">
          <span className="truncate text-mov-body font-semibold text-mov-fg">{item.title}</span>
          {item.favourite && (
            <span role="img" aria-label={t("movies.favourites.marker")} className="flex text-mov-art-pink">
              <HeartIcon filled className="size-3.5" />
            </span>
          )}
        </span>
        <span className="flex flex-wrap items-center gap-2">
          <RatingDots rating={item.rating} />
          {item.watchCount > 1 && (
            <span className="text-xs text-mov-muted">{t("movies.gezien.rewatches", { n: String(item.watchCount) })}</span>
          )}
        </span>
      </span>
      {genre && <span className="shrink-0 text-xs text-mov-muted">{genreLabel(genre)}</span>}
    </Link>
  );
}
