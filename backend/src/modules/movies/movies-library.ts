import { and, asc, count, eq, isNotNull, sql } from "drizzle-orm";
import db from "../../db/client";
import { movieEntries, movieWatches } from "../../db/schema";
import type { StatsPeriod, WatchlistSort } from "../../shared/movies";
import type {
  MovieCounts,
  MovieEntryInput,
  MovieEntryState,
  MovieFavourite,
  MovieLibraryEntry,
  MovieStats,
  MovieSummary,
  MovieWatchInput,
  MovieWatchPatch,
  MovieWatchedPage,
  MovieWatchedQuery,
  MovieWatchlist,
} from "../../types/movies";
import type { CatalogConnection } from "./catalog-db";
import type { MoviesMedia } from "./movies-media";
import { LibraryLists, type MatchLookup } from "./movies-library-lists";
import { LibraryMutations } from "./movies-library-mutations";

export type { MatchLookup };

export class MoviesLibrary {
  private readonly versions = new Map<number, number>();
  private readonly mutations: LibraryMutations;
  private readonly lists: LibraryLists;

  constructor(
    readonly connection: CatalogConnection,
    readonly media: MoviesMedia,
    readonly matchMany: MatchLookup,
  ) {
    this.mutations = new LibraryMutations(connection, {
      bump: (userId) => this.bumpLibraryVersion(userId),
      state: (userId, tconst) => this.entryState(userId, tconst),
    });
    this.lists = new LibraryLists(connection, media, matchMany);
  }

  libraryVersion(userId: number): number {
    return this.versions.get(userId) ?? 0;
  }

  bumpLibraryVersion(userId: number): number {
    const next = this.libraryVersion(userId) + 1;
    this.versions.set(userId, next);
    return next;
  }

  counts(userId: number): MovieCounts {
    const counts = { watched: 0, watchlist: 0, hidden: 0, favourites: 0 };
    for (const entry of this.entries(userId)) {
      if (entry.watchCount > 0) counts.watched++;
      if (entry.onWatchlist) counts.watchlist++;
      if (entry.dismissed) counts.hidden++;
      if (entry.favourite) counts.favourites++;
    }
    return counts;
  }

  entries(userId: number): MovieLibraryEntry[] {
    return db
      .select({
        tconst: movieEntries.tconst,
        title: movieEntries.title,
        year: movieEntries.year,
        rating: movieEntries.rating,
        onWatchlist: movieEntries.onWatchlist,
        dismissed: isNotNull(movieEntries.dismissedAt),
        favourite: isNotNull(movieEntries.favouriteAt),
        watchCount: count(movieWatches.id),
      })
      .from(movieEntries)
      .leftJoin(movieWatches, eq(movieWatches.entryId, movieEntries.id))
      .where(eq(movieEntries.userId, userId))
      .groupBy(movieEntries.id)
      .all()
      .map((row) => ({ ...row, dismissed: Boolean(row.dismissed), favourite: Boolean(row.favourite) }));
  }

  entryState(userId: number, tconst: string): MovieEntryState | null {
    const entry = db
      .select()
      .from(movieEntries)
      .where(and(eq(movieEntries.userId, userId), eq(movieEntries.tconst, tconst)))
      .get();
    if (!entry) return null;
    const watches = db
      .select({
        id: movieWatches.id,
        watchedOn: movieWatches.watchedOn,
        note: movieWatches.note,
        createdAt: movieWatches.createdAt,
      })
      .from(movieWatches)
      .where(eq(movieWatches.entryId, entry.id))
      .orderBy(sql`${movieWatches.watchedOn} IS NULL`, asc(movieWatches.watchedOn), asc(movieWatches.id))
      .all();
    return {
      rating: entry.rating,
      onWatchlist: entry.onWatchlist,
      watchlistAddedAt: entry.watchlistAddedAt,
      dismissed: entry.dismissedAt !== null,
      favourite: entry.favouriteAt !== null,
      watches,
    };
  }

  updateEntry(userId: number, tconst: string, input: MovieEntryInput): MovieEntryState {
    return this.mutations.updateEntry(userId, tconst, input);
  }

  addWatch(userId: number, tconst: string, input: MovieWatchInput): MovieEntryState {
    return this.mutations.addWatch(userId, tconst, input);
  }

  updateWatch(userId: number, watchId: number, patch: MovieWatchPatch): MovieEntryState {
    return this.mutations.updateWatch(userId, watchId, patch);
  }

  removeWatch(userId: number, watchId: number): MovieEntryState | null {
    return this.mutations.removeWatch(userId, watchId);
  }

  dismiss(userId: number, tconst: string): MovieEntryState {
    return this.mutations.dismiss(userId, tconst);
  }

  undismiss(userId: number, tconst: string): MovieEntryState | null {
    return this.mutations.undismiss(userId, tconst);
  }

  favourite(userId: number, tconst: string): MovieEntryState {
    return this.mutations.favourite(userId, tconst);
  }

  unfavourite(userId: number, tconst: string): MovieEntryState | null {
    return this.mutations.unfavourite(userId, tconst);
  }

  favourites(userId: number): MovieFavourite[] {
    return this.lists.favourites(userId);
  }

  hidden(userId: number): MovieSummary[] {
    return this.lists.hidden(userId);
  }

  watchlist(userId: number, sort: WatchlistSort): MovieWatchlist {
    return this.lists.watchlist(userId, sort);
  }

  latestWatchlist(userId: number, limit: number): MovieSummary[] {
    return this.lists.latestWatchlist(userId, limit);
  }

  watched(userId: number, query: MovieWatchedQuery): MovieWatchedPage {
    return this.lists.watched(userId, query);
  }

  stats(userId: number, period: StatsPeriod): MovieStats {
    return this.lists.stats(userId, period);
  }
}
