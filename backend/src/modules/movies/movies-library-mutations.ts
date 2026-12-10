import { and, count, eq } from "drizzle-orm";
import db from "../../db/client";
import { movieEntries, movieWatches } from "../../db/schema";
import type { MovieEntryInput, MovieEntryState, MovieWatchInput, MovieWatchPatch } from "../../types/movies";
import { AppError, NotFoundError, ValidationError } from "../../utils/errors";
import type { CatalogConnection } from "./catalog-db";
import {
  checkRating,
  checkWatchDate,
  EMPTY_ENTRY_STATE,
  type EntryRow,
  isEmptyEntry,
  normalizeNote,
} from "./movies-library-rules";

type LibraryTx = Parameters<Parameters<typeof db.transaction>[0]>[0];

export interface LibraryMutationHooks {
  bump: (userId: number) => void;
  state: (userId: number, tconst: string) => MovieEntryState | null;
}

function findEntry(tx: LibraryTx, userId: number, tconst: string): EntryRow | undefined {
  return tx
    .select()
    .from(movieEntries)
    .where(and(eq(movieEntries.userId, userId), eq(movieEntries.tconst, tconst)))
    .get();
}

function watchCount(tx: LibraryTx, entryId: number): number {
  return tx.select({ total: count() }).from(movieWatches).where(eq(movieWatches.entryId, entryId)).get()?.total ?? 0;
}

function dropIfEmpty(tx: LibraryTx, entryId: number): boolean {
  const entry = tx.select().from(movieEntries).where(eq(movieEntries.id, entryId)).get();
  if (!entry || !isEmptyEntry(entry, watchCount(tx, entryId))) return false;
  tx.delete(movieEntries).where(eq(movieEntries.id, entryId)).run();
  return true;
}

export class LibraryMutations {
  constructor(
    private readonly connection: CatalogConnection,
    private readonly hooks: LibraryMutationHooks,
  ) {}

  private ensureEntry(tx: LibraryTx, userId: number, tconst: string, now: number): EntryRow {
    const existing = findEntry(tx, userId, tconst);
    const movie = this.connection.summaries([tconst]).get(tconst);
    if (existing) {
      if (!movie || (movie.title === existing.title && movie.year === existing.year)) return existing;
      return tx
        .update(movieEntries)
        .set({ title: movie.title, year: movie.year, updatedAt: now })
        .where(eq(movieEntries.id, existing.id))
        .returning()
        .get();
    }
    if (!movie) {
      if (!this.connection.get()) throw new AppError(503, "movies.catalogMissing");
      throw new NotFoundError("movies.notFound");
    }
    return tx
      .insert(movieEntries)
      .values({ userId, tconst, title: movie.title, year: movie.year, createdAt: now, updatedAt: now })
      .returning()
      .get();
  }

  private finish(userId: number, tconst: string): MovieEntryState | null {
    this.hooks.bump(userId);
    return this.hooks.state(userId, tconst);
  }

  updateEntry(userId: number, tconst: string, input: MovieEntryInput): MovieEntryState {
    checkRating(input.rating);
    const now = Date.now();
    db.transaction((tx) => {
      const entry = this.ensureEntry(tx, userId, tconst, now);
      const changes: Partial<EntryRow> = { updatedAt: now };
      if (input.rating !== undefined) changes.rating = input.rating;
      if (input.onWatchlist === true) {
        changes.onWatchlist = true;
        changes.watchlistAddedAt = entry.onWatchlist ? (entry.watchlistAddedAt ?? now) : now;
        changes.dismissedAt = null;
      } else if (input.onWatchlist === false) {
        changes.onWatchlist = false;
        changes.watchlistAddedAt = null;
      }
      tx.update(movieEntries).set(changes).where(eq(movieEntries.id, entry.id)).run();
      dropIfEmpty(tx, entry.id);
    });
    return this.finish(userId, tconst) ?? EMPTY_ENTRY_STATE;
  }

  addWatch(userId: number, tconst: string, input: MovieWatchInput): MovieEntryState {
    checkWatchDate(input.watchedOn);
    checkRating(input.rating);
    const note = normalizeNote(input.note) ?? null;
    const now = Date.now();
    db.transaction((tx) => {
      const entry = this.ensureEntry(tx, userId, tconst, now);
      const changes: Partial<EntryRow> = {
        onWatchlist: false,
        watchlistAddedAt: null,
        dismissedAt: null,
        updatedAt: now,
      };
      if (input.rating !== undefined) changes.rating = input.rating;
      tx.update(movieEntries).set(changes).where(eq(movieEntries.id, entry.id)).run();
      tx.insert(movieWatches).values({ entryId: entry.id, watchedOn: input.watchedOn, note, createdAt: now }).run();
      if (input.favourite !== undefined) {
        tx.update(movieEntries)
          .set({ favouriteAt: input.favourite ? (entry.favouriteAt ?? now) : null })
          .where(eq(movieEntries.id, entry.id))
          .run();
      }
    });
    return this.finish(userId, tconst) ?? EMPTY_ENTRY_STATE;
  }

  private ownedWatch(tx: LibraryTx, userId: number, watchId: number) {
    const row = tx
      .select({ watchId: movieWatches.id, entryId: movieEntries.id, tconst: movieEntries.tconst })
      .from(movieWatches)
      .innerJoin(movieEntries, eq(movieEntries.id, movieWatches.entryId))
      .where(and(eq(movieWatches.id, watchId), eq(movieEntries.userId, userId)))
      .get();
    if (!row) throw new NotFoundError("movies.watchNotFound");
    return row;
  }

  updateWatch(userId: number, watchId: number, patch: MovieWatchPatch): MovieEntryState {
    checkWatchDate(patch.watchedOn);
    const note = normalizeNote(patch.note);
    const now = Date.now();
    const tconst = db.transaction((tx) => {
      const owned = this.ownedWatch(tx, userId, watchId);
      const changes: { watchedOn?: string | null; note?: string | null } = {};
      if (patch.watchedOn !== undefined) changes.watchedOn = patch.watchedOn;
      if (note !== undefined) changes.note = note;
      if (Object.keys(changes).length > 0) {
        tx.update(movieWatches).set(changes).where(eq(movieWatches.id, watchId)).run();
      }
      tx.update(movieEntries).set({ updatedAt: now }).where(eq(movieEntries.id, owned.entryId)).run();
      return owned.tconst;
    });
    return this.finish(userId, tconst) ?? EMPTY_ENTRY_STATE;
  }

  removeWatch(userId: number, watchId: number): MovieEntryState | null {
    const now = Date.now();
    const tconst = db.transaction((tx) => {
      const owned = this.ownedWatch(tx, userId, watchId);
      tx.delete(movieWatches).where(eq(movieWatches.id, watchId)).run();
      const changes: Partial<EntryRow> = { updatedAt: now };
      if (watchCount(tx, owned.entryId) === 0) changes.favouriteAt = null;
      tx.update(movieEntries).set(changes).where(eq(movieEntries.id, owned.entryId)).run();
      dropIfEmpty(tx, owned.entryId);
      return owned.tconst;
    });
    return this.finish(userId, tconst);
  }

  dismiss(userId: number, tconst: string): MovieEntryState {
    const now = Date.now();
    db.transaction((tx) => {
      const existing = findEntry(tx, userId, tconst);
      if (existing && watchCount(tx, existing.id) > 0) throw new ValidationError("movies.cannotDismissWatched");
      const entry = this.ensureEntry(tx, userId, tconst, now);
      tx.update(movieEntries)
        .set({ dismissedAt: entry.dismissedAt ?? now, onWatchlist: false, watchlistAddedAt: null, updatedAt: now })
        .where(eq(movieEntries.id, entry.id))
        .run();
    });
    return this.finish(userId, tconst) ?? EMPTY_ENTRY_STATE;
  }

  favourite(userId: number, tconst: string): MovieEntryState {
    const now = Date.now();
    db.transaction((tx) => {
      const entry = findEntry(tx, userId, tconst);
      if (!entry || watchCount(tx, entry.id) === 0) throw new ValidationError("movies.cannotFavouriteUnwatched");
      tx.update(movieEntries)
        .set({ favouriteAt: entry.favouriteAt ?? now, updatedAt: now })
        .where(eq(movieEntries.id, entry.id))
        .run();
    });
    return this.finish(userId, tconst) ?? EMPTY_ENTRY_STATE;
  }

  unfavourite(userId: number, tconst: string): MovieEntryState | null {
    const now = Date.now();
    const changed = db.transaction((tx) => {
      const entry = findEntry(tx, userId, tconst);
      if (!entry) return false;
      tx.update(movieEntries).set({ favouriteAt: null, updatedAt: now }).where(eq(movieEntries.id, entry.id)).run();
      return true;
    });
    return changed ? this.finish(userId, tconst) : null;
  }

  undismiss(userId: number, tconst: string): MovieEntryState | null {
    const now = Date.now();
    const changed = db.transaction((tx) => {
      const entry = findEntry(tx, userId, tconst);
      if (!entry) return false;
      tx.update(movieEntries).set({ dismissedAt: null, updatedAt: now }).where(eq(movieEntries.id, entry.id)).run();
      dropIfEmpty(tx, entry.id);
      return true;
    });
    return changed ? this.finish(userId, tconst) : null;
  }
}
