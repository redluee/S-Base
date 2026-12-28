import { and, count, desc, eq, isNotNull, sql } from "drizzle-orm";
import db from "../../db/client";
import { movieEntries, movieWatches } from "../../db/schema";
import { today } from "../../shared/dates";
import { type StatsPeriod, WATCHED_PAGE_SIZE, WATCHED_PAGE_SIZE_MAX, type WatchlistSort } from "../../shared/movies";
import type {
  MovieFavourite,
  MovieStats,
  MovieSummary,
  MovieWatchedPage,
  MovieWatchedQuery,
  MovieWatchlist,
  WatchlistItem,
} from "../../types/movies";
import type { CatalogConnection } from "./catalog-db";
import type { MoviesMedia } from "./movies-media";
import { type EntryRow, snapshotSummary, withoutImages } from "./movies-library-rules";

export type MatchLookup = (userId: number, tconsts: string[]) => Map<string, number>;

const STATS_GENRE_LIMIT = 5;

type Snapshot = Pick<EntryRow, "tconst" | "title" | "year">;

function compareNullsLast(a: number | null, b: number | null, direction: 1 | -1): number {
  if (a === null || b === null) return a === b ? 0 : a === null ? 1 : -1;
  return (a - b) * direction;
}

export function sortWatchlist(items: WatchlistItem[], sort: WatchlistSort): WatchlistItem[] {
  const byAdded = (a: WatchlistItem, b: WatchlistItem) => b.addedAt - a.addedAt || a.tconst.localeCompare(b.tconst);
  return [...items].sort((a, b) => {
    if (sort === "match") return compareNullsLast(a.match, b.match, -1) || byAdded(a, b);
    if (sort === "runtime") return compareNullsLast(a.runtime, b.runtime, 1) || byAdded(a, b);
    return byAdded(a, b);
  });
}

function roundOne(value: number): number {
  return Math.round(value * 10) / 10;
}

export class LibraryLists {
  constructor(
    private readonly connection: CatalogConnection,
    private readonly media: MoviesMedia,
    private readonly matchMany: MatchLookup,
  ) {}

  private summarize(rows: Snapshot[]): MovieSummary[] {
    const catalog = this.connection.summaries(rows.map((row) => row.tconst));
    const summaries = rows.map((row) => catalog.get(row.tconst) ?? snapshotSummary(row));
    const missing = withoutImages(summaries.filter((movie) => catalog.has(movie.tconst)));
    if (missing.length > 0) this.media.queueMissing(missing);
    return summaries;
  }

  hidden(userId: number): MovieSummary[] {
    const rows = db
      .select({ tconst: movieEntries.tconst, title: movieEntries.title, year: movieEntries.year })
      .from(movieEntries)
      .where(and(eq(movieEntries.userId, userId), isNotNull(movieEntries.dismissedAt)))
      .orderBy(desc(movieEntries.dismissedAt), desc(movieEntries.id))
      .all();
    return this.summarize(rows);
  }

  favourites(userId: number): MovieFavourite[] {
    const rows = db
      .select({
        tconst: movieEntries.tconst,
        title: movieEntries.title,
        year: movieEntries.year,
        rating: movieEntries.rating,
        favouritedAt: sql<number>`${movieEntries.favouriteAt}`,
        lastWatchedOn: sql<string | null>`max(${movieWatches.watchedOn})`,
      })
      .from(movieEntries)
      .innerJoin(movieWatches, eq(movieWatches.entryId, movieEntries.id))
      .where(and(eq(movieEntries.userId, userId), isNotNull(movieEntries.favouriteAt)))
      .groupBy(movieEntries.id)
      .orderBy(desc(movieEntries.favouriteAt), desc(movieEntries.id))
      .all();
    return this.summarize(rows).map((movie, index) => ({
      ...movie,
      rating: rows[index].rating,
      lastWatchedOn: rows[index].lastWatchedOn,
      favouritedAt: rows[index].favouritedAt,
    }));
  }

  watchlist(userId: number, sort: WatchlistSort): MovieWatchlist {
    const rows = db
      .select({
        tconst: movieEntries.tconst,
        title: movieEntries.title,
        year: movieEntries.year,
        addedAt: sql<number>`coalesce(${movieEntries.watchlistAddedAt}, ${movieEntries.createdAt})`,
      })
      .from(movieEntries)
      .where(and(eq(movieEntries.userId, userId), eq(movieEntries.onWatchlist, true)))
      .all();
    const summaries = this.summarize(rows);
    const matches =
      rows.length > 0
        ? this.matchMany(
            userId,
            rows.map((row) => row.tconst),
          )
        : new Map<string, number>();
    const items = summaries.map((movie, index) => ({
      ...movie,
      addedAt: rows[index].addedAt,
      match: matches.get(movie.tconst) ?? null,
    }));
    return {
      items: sortWatchlist(items, sort),
      totalRuntime: items.reduce((sum, item) => sum + (item.runtime ?? 0), 0),
    };
  }

  latestWatchlist(userId: number, limit: number): MovieSummary[] {
    const rows = db
      .select({ tconst: movieEntries.tconst, title: movieEntries.title, year: movieEntries.year })
      .from(movieEntries)
      .where(and(eq(movieEntries.userId, userId), eq(movieEntries.onWatchlist, true)))
      .orderBy(desc(sql`coalesce(${movieEntries.watchlistAddedAt}, ${movieEntries.createdAt})`), desc(movieEntries.id))
      .limit(limit)
      .all();
    return this.summarize(rows);
  }

  watched(userId: number, query: MovieWatchedQuery): MovieWatchedPage {
    const limit = Math.min(Math.max(1, Math.floor(query.limit ?? WATCHED_PAGE_SIZE)), WATCHED_PAGE_SIZE_MAX);
    const offset = Math.max(0, Math.floor(query.offset ?? 0));
    const lastWatchedOn = sql<string | null>`max(${movieWatches.watchedOn})`;
    const rows = db
      .select({
        tconst: movieEntries.tconst,
        title: movieEntries.title,
        year: movieEntries.year,
        rating: movieEntries.rating,
        favouriteAt: movieEntries.favouriteAt,
        lastWatchedOn,
        watchCount: count(movieWatches.id),
      })
      .from(movieEntries)
      .innerJoin(movieWatches, eq(movieWatches.entryId, movieEntries.id))
      .where(eq(movieEntries.userId, userId))
      .groupBy(movieEntries.id)
      .orderBy(
        sql`${lastWatchedOn} IS NULL`,
        desc(lastWatchedOn),
        desc(sql`max(${movieWatches.createdAt})`),
        desc(movieEntries.id),
      )
      .limit(limit)
      .offset(offset)
      .all();
    const total =
      db
        .select({ total: sql<number>`count(DISTINCT ${movieEntries.id})` })
        .from(movieEntries)
        .innerJoin(movieWatches, eq(movieWatches.entryId, movieEntries.id))
        .where(eq(movieEntries.userId, userId))
        .get()?.total ?? 0;
    const summaries = this.summarize(rows);
    return {
      items: summaries.map((movie, index) => ({
        ...movie,
        rating: rows[index].rating,
        lastWatchedOn: rows[index].lastWatchedOn,
        watchCount: rows[index].watchCount,
        favourite: rows[index].favouriteAt !== null,
      })),
      total,
    };
  }

  stats(userId: number, period: StatsPeriod, now: Date = new Date()): MovieStats {
    const year = today(now).slice(0, 4);
    const watches = db
      .select({
        entryId: movieEntries.id,
        tconst: movieEntries.tconst,
        rating: movieEntries.rating,
        watchedOn: movieWatches.watchedOn,
      })
      .from(movieWatches)
      .innerJoin(movieEntries, eq(movieEntries.id, movieWatches.entryId))
      .where(eq(movieEntries.userId, userId))
      .all();
    const inYear = (watchedOn: string | null) => watchedOn?.startsWith(`${year}-`) ?? false;
    const periodWatches = period === "year" ? watches.filter((watch) => inYear(watch.watchedOn)) : watches;
    const entries = new Map(periodWatches.map((watch) => [watch.entryId, watch]));
    const catalog = this.connection.summaries([...entries.values()].map((entry) => entry.tconst));

    const minutes = periodWatches.reduce((sum, watch) => sum + (catalog.get(watch.tconst)?.runtime ?? 0), 0);
    const ratings = [...entries.values()].flatMap((entry) => (entry.rating === null ? [] : [entry.rating]));
    const genres = new Map<string, number>();
    for (const entry of entries.values()) {
      for (const genre of catalog.get(entry.tconst)?.genres ?? []) genres.set(genre, (genres.get(genre) ?? 0) + 1);
    }
    return {
      total: new Set(watches.map((watch) => watch.entryId)).size,
      thisYear: new Set(watches.filter((watch) => inYear(watch.watchedOn)).map((watch) => watch.entryId)).size,
      hours: Math.round(minutes / 60),
      averageRating:
        ratings.length === 0 ? null : roundOne(ratings.reduce((sum, value) => sum + value, 0) / ratings.length),
      byGenre: [...genres.entries()]
        .map(([genre, total]) => ({ genre, count: total }))
        .sort((a, b) => b.count - a.count || a.genre.localeCompare(b.genre))
        .slice(0, STATS_GENRE_LIMIT),
    };
  }
}
