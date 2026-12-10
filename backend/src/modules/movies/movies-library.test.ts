import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { movies } from "../../context";
import db from "../../db/client";
import { movieEntries, movieWatches } from "../../db/schema";
import { today } from "../../shared/dates";
import type { WatchlistItem } from "../../types/movies";
import { setupTestDb } from "../../test-utils";
import { CatalogConnection } from "./catalog-db";
import { MoviesLibrary } from "./movies-library";
import { sortWatchlist } from "./movies-library-lists";
import { MoviesMedia } from "./movies-media";
import { createTestCatalog, removeTestCatalog } from "./test-catalog";

const library = movies.library;
let adminId: number;
let testerId: number;

const year = Number(today().slice(0, 4));
const thisYear = (monthDay: string) => `${year}-${monthDay}`;
const daysAgo = (days: number) => today(new Date(Date.now() - days * 86_400_000));

function expectError(fn: () => unknown, status: number, key: string) {
  try {
    fn();
  } catch (error) {
    expect(error).toMatchObject({ status, key });
    return;
  }
  throw new Error(`expected ${key}`);
}

beforeEach(async () => {
  ({ adminId, testerId } = await setupTestDb());
  db.delete(movieEntries).run();
  createTestCatalog([
    { tconst: "tt0000001", title: "Alpha", year: 1994, runtime: 120, genres: ["Drama"], directors: ["Dee Rector"] },
    { tconst: "tt0000002", title: "Bravo", year: 2001, runtime: 90, genres: ["Comedy", "Drama"] },
    { tconst: "tt0000003", title: "Charlie", year: 2010, runtime: null, genres: ["Sci-Fi"] },
    {
      tconst: "tt0000004",
      title: "Delta",
      year: 2020,
      runtime: 100,
      genres: ["Drama", "Thriller"],
      media: { titleEn: "Delta English", backdropPath: "/delta.jpg" },
    },
  ]);
});

afterEach(() => {
  removeTestCatalog();
  movies.connection.reload();
});

describe("addWatch", () => {
  it("creates an entry with a catalogue snapshot and clears watchlist and dismissal", () => {
    library.updateEntry(adminId, "tt0000004", { onWatchlist: true });
    const state = library.addWatch(adminId, "tt0000004", { watchedOn: daysAgo(1), note: "  mooi  ", rating: 4 });
    expect(state.onWatchlist).toBe(false);
    expect(state.watchlistAddedAt).toBeNull();
    expect(state.dismissed).toBe(false);
    expect(state.rating).toBe(4);
    expect(state.watches).toHaveLength(1);
    expect(state.watches[0]).toMatchObject({ watchedOn: daysAgo(1), note: "mooi" });
    const row = db.select().from(movieEntries).where(eq(movieEntries.tconst, "tt0000004")).get();
    expect(row).toMatchObject({ title: "Delta English", year: 2020 });
  });

  it("keeps the rating when none is given and clears it on an explicit null", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: 5 });
    expect(library.addWatch(adminId, "tt0000001", { watchedOn: null }).rating).toBe(5);
    const cleared = library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: null });
    expect(cleared.rating).toBeNull();
    expect(cleared.watches).toHaveLength(3);
  });

  it("refreshes an existing snapshot from the catalogue", () => {
    const now = Date.now();
    db.insert(movieEntries)
      .values({ userId: adminId, tconst: "tt0000002", title: "Old", year: 1900, createdAt: now, updatedAt: now })
      .run();
    library.addWatch(adminId, "tt0000002", { watchedOn: null });
    expect(db.select().from(movieEntries).where(eq(movieEntries.tconst, "tt0000002")).get()).toMatchObject({
      title: "Bravo",
      year: 2001,
    });
  });

  it("requires the movie in the catalogue unless a snapshot exists", () => {
    expectError(() => library.addWatch(adminId, "tt0999999", { watchedOn: null }), 404, "movies.notFound");
    const now = Date.now();
    db.insert(movieEntries)
      .values({
        userId: adminId,
        tconst: "tt0999999",
        title: "Gone",
        year: 1999,
        rating: 3,
        createdAt: now,
        updatedAt: now,
      })
      .run();
    expect(library.addWatch(adminId, "tt0999999", { watchedOn: null }).watches).toHaveLength(1);
    expect(library.watched(adminId, {}).items[0]).toMatchObject({ tconst: "tt0999999", title: "Gone", year: 1999 });
  });

  it("answers 503 when creating an entry without a catalogue", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: null });
    removeTestCatalog();
    movies.connection.reload();
    expectError(() => library.addWatch(adminId, "tt0000002", { watchedOn: null }), 503, "movies.catalogMissing");
    expectError(() => library.updateEntry(adminId, "tt0000002", { onWatchlist: true }), 503, "movies.catalogMissing");
    expect(library.addWatch(adminId, "tt0000001", { watchedOn: null }).watches).toHaveLength(2);
  });

  it("validates rating, date and note", () => {
    expectError(
      () => library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: 6 }),
      400,
      "movies.invalidRating",
    );
    expectError(
      () => library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: 2.5 }),
      400,
      "movies.invalidRating",
    );
    expectError(() => library.addWatch(adminId, "tt0000001", { watchedOn: daysAgo(-2) }), 400, "movies.invalidDate");
    expectError(() => library.addWatch(adminId, "tt0000001", { watchedOn: "1887-12-31" }), 400, "movies.invalidDate");
    expectError(() => library.addWatch(adminId, "tt0000001", { watchedOn: "2020-02-30" }), 400, "movies.invalidDate");
    expectError(
      () => library.addWatch(adminId, "tt0000001", { watchedOn: null, note: "x".repeat(501) }),
      400,
      "movies.noteTooLong",
    );
    expect(
      library.addWatch(adminId, "tt0000001", { watchedOn: "1888-01-01", note: "x".repeat(500) }).watches,
    ).toHaveLength(1);
    expect(library.addWatch(adminId, "tt0000001", { watchedOn: today() }).watches).toHaveLength(2);
  });

  it("bumps the library version on every mutation", () => {
    const start = library.libraryVersion(adminId);
    const testerStart = library.libraryVersion(testerId);
    const state = library.addWatch(adminId, "tt0000001", { watchedOn: null });
    library.updateWatch(adminId, state.watches[0].id, { note: "n" });
    library.updateEntry(adminId, "tt0000001", { rating: 3 });
    library.removeWatch(adminId, state.watches[0].id);
    library.dismiss(adminId, "tt0000002");
    library.undismiss(adminId, "tt0000002");
    expect(library.libraryVersion(adminId)).toBe(start + 6);
    expect(library.libraryVersion(testerId)).toBe(testerStart);
  });
});

describe("updateEntry", () => {
  it("adds to and removes from the watchlist, deleting the then empty entry", () => {
    const added = library.updateEntry(adminId, "tt0000001", { onWatchlist: true });
    expect(added.onWatchlist).toBe(true);
    expect(added.watchlistAddedAt).toBeNumber();
    const again = library.updateEntry(adminId, "tt0000001", { onWatchlist: true });
    expect(again.watchlistAddedAt).toBe(added.watchlistAddedAt);
    const removed = library.updateEntry(adminId, "tt0000001", { onWatchlist: false });
    expect(removed).toEqual({
      rating: null,
      onWatchlist: false,
      watchlistAddedAt: null,
      dismissed: false,
      favourite: false,
      watches: [],
    });
    expect(library.entryState(adminId, "tt0000001")).toBeNull();
  });

  it("adding to the watchlist undoes a dismissal", () => {
    library.dismiss(adminId, "tt0000001");
    const state = library.updateEntry(adminId, "tt0000001", { onWatchlist: true });
    expect(state).toMatchObject({ dismissed: false, onWatchlist: true });
  });

  it("sets and clears a rating", () => {
    expect(library.updateEntry(adminId, "tt0000001", { rating: 2 }).rating).toBe(2);
    expect(library.updateEntry(adminId, "tt0000001", { rating: null }).rating).toBeNull();
    expect(library.entryState(adminId, "tt0000001")).toBeNull();
    expectError(() => library.updateEntry(adminId, "tt0000001", { rating: 0 }), 400, "movies.invalidRating");
    expectError(() => library.updateEntry(adminId, "tt0999999", { onWatchlist: true }), 404, "movies.notFound");
  });
});

describe("watches", () => {
  it("updates the date and note of an owned watch", () => {
    const { watches } = library.addWatch(adminId, "tt0000001", { watchedOn: null, note: "a" });
    const state = library.updateWatch(adminId, watches[0].id, { watchedOn: daysAgo(3), note: "" });
    expect(state.watches[0]).toMatchObject({ watchedOn: daysAgo(3), note: null });
    expect(library.updateWatch(adminId, watches[0].id, { note: "b" }).watches[0].watchedOn).toBe(daysAgo(3));
    expectError(
      () => library.updateWatch(adminId, watches[0].id, { watchedOn: "18-01-2020" }),
      400,
      "movies.invalidDate",
    );
  });

  it("treats another user's watch as missing", () => {
    const { watches } = library.addWatch(adminId, "tt0000001", { watchedOn: null });
    expectError(() => library.updateWatch(testerId, watches[0].id, { note: "x" }), 404, "movies.watchNotFound");
    expectError(() => library.removeWatch(testerId, watches[0].id), 404, "movies.watchNotFound");
    expectError(() => library.removeWatch(adminId, 999_999), 404, "movies.watchNotFound");
    expect(library.entryState(adminId, "tt0000001")?.watches).toHaveLength(1);
  });

  it("keeps the entry and rating after the last watch is removed", () => {
    const { watches } = library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: 4 });
    const state = library.removeWatch(adminId, watches[0].id);
    expect(state).toMatchObject({ rating: 4, watches: [] });
    expect(library.counts(adminId).watched).toBe(0);
  });

  it("deletes an entry left with nothing", () => {
    const { watches } = library.addWatch(adminId, "tt0000001", { watchedOn: null });
    expect(library.removeWatch(adminId, watches[0].id)).toBeNull();
    expect(db.select().from(movieEntries).all()).toHaveLength(0);
    expect(db.select().from(movieWatches).all()).toHaveLength(0);
  });
});

describe("dismiss", () => {
  it("hides a movie, takes it off the watchlist and lists it", () => {
    library.updateEntry(adminId, "tt0000002", { onWatchlist: true });
    const state = library.dismiss(adminId, "tt0000002");
    expect(state).toMatchObject({ dismissed: true, onWatchlist: false, watchlistAddedAt: null });
    library.dismiss(adminId, "tt0000004");
    expect(library.hidden(adminId).map((movie) => movie.tconst)).toEqual(["tt0000004", "tt0000002"]);
    expect(library.hidden(testerId)).toEqual([]);
  });

  it("refuses to dismiss a watched movie", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: null });
    expectError(() => library.dismiss(adminId, "tt0000001"), 400, "movies.cannotDismissWatched");
    expectError(() => library.dismiss(adminId, "tt0999999"), 404, "movies.notFound");
  });

  it("undismiss restores the entry or removes it when empty", () => {
    library.dismiss(adminId, "tt0000001");
    expect(library.undismiss(adminId, "tt0000001")).toBeNull();
    expect(library.entryState(adminId, "tt0000001")).toBeNull();
    library.updateEntry(adminId, "tt0000002", { rating: 3 });
    library.dismiss(adminId, "tt0000002");
    expect(library.undismiss(adminId, "tt0000002")).toMatchObject({ dismissed: false, rating: 3 });
    expect(library.undismiss(testerId, "tt0000002")).toBeNull();
  });
});

describe("favourites", () => {
  it("only favourites watched movies", () => {
    expectError(() => library.favourite(adminId, "tt0000001"), 400, "movies.cannotFavouriteUnwatched");
    library.updateEntry(adminId, "tt0000001", { onWatchlist: true });
    expectError(() => library.favourite(adminId, "tt0000001"), 400, "movies.cannotFavouriteUnwatched");
    expect(library.entryState(adminId, "tt0000001")?.favourite).toBe(false);
  });

  it("marks, lists newest first, counts and unmarks without touching other state", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: daysAgo(3), rating: 4 });
    library.addWatch(adminId, "tt0000004", { watchedOn: null });
    library.updateEntry(adminId, "tt0000002", { onWatchlist: true });
    const version = library.libraryVersion(adminId);
    const state = library.favourite(adminId, "tt0000001");
    expect(state).toMatchObject({ favourite: true, rating: 4, onWatchlist: false, dismissed: false });
    expect(library.libraryVersion(adminId)).toBe(version + 1);
    const first = db.select().from(movieEntries).where(eq(movieEntries.tconst, "tt0000001")).get()?.favouriteAt;
    library.favourite(adminId, "tt0000001");
    expect(db.select().from(movieEntries).where(eq(movieEntries.tconst, "tt0000001")).get()?.favouriteAt).toBe(first);
    db.update(movieEntries)
      .set({ favouriteAt: (first ?? 0) - 1000 })
      .where(eq(movieEntries.tconst, "tt0000001"))
      .run();
    library.favourite(adminId, "tt0000004");

    const list = library.favourites(adminId);
    expect(list.map((movie) => movie.tconst)).toEqual(["tt0000004", "tt0000001"]);
    expect(list[1]).toMatchObject({ title: "Alpha", rating: 4, lastWatchedOn: daysAgo(3) });
    expect(list[1].favouritedAt).toBe((first ?? 0) - 1000);
    expect(list[0]).toMatchObject({ title: "Delta English", rating: null, lastWatchedOn: null });
    expect(library.counts(adminId)).toMatchObject({ watched: 2, watchlist: 1, favourites: 2 });
    expect(library.entries(adminId).find((entry) => entry.tconst === "tt0000001")?.favourite).toBe(true);
    expect(library.entries(adminId).find((entry) => entry.tconst === "tt0000002")?.favourite).toBe(false);
    const watched = library.watched(adminId, {}).items;
    expect(watched.find((item) => item.tconst === "tt0000001")?.favourite).toBe(true);

    expect(library.entryState(adminId, "tt0000002")).toMatchObject({ onWatchlist: true, favourite: false });
    const unmarked = library.unfavourite(adminId, "tt0000001");
    expect(unmarked).toMatchObject({ favourite: false, rating: 4 });
    expect(unmarked?.watches).toHaveLength(1);
    expect(library.unfavourite(adminId, "tt0000003")).toBeNull();
    expect(library.favourites(adminId).map((movie) => movie.tconst)).toEqual(["tt0000004"]);
    expect(library.favourites(testerId)).toEqual([]);
  });

  it("clears the favourite when the last watch is deleted", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: daysAgo(2), rating: 5 });
    const state = library.addWatch(adminId, "tt0000001", { watchedOn: daysAgo(1) });
    library.favourite(adminId, "tt0000001");
    const afterFirst = library.removeWatch(adminId, state.watches[0].id);
    expect(afterFirst?.favourite).toBe(true);
    const afterLast = library.removeWatch(adminId, state.watches[1].id);
    expect(afterLast).toMatchObject({ favourite: false, rating: 5, watches: [] });
    expect(library.favourites(adminId)).toEqual([]);
    expect(library.counts(adminId).favourites).toBe(0);
  });

  it("keeps favourites per user", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: null });
    library.favourite(adminId, "tt0000001");
    expectError(() => library.favourite(testerId, "tt0000001"), 400, "movies.cannotFavouriteUnwatched");
    library.addWatch(testerId, "tt0000001", { watchedOn: null });
    expect(library.entryState(testerId, "tt0000001")?.favourite).toBe(false);
    expect(library.unfavourite(testerId, "tt0000001")?.favourite).toBe(false);
    expect(library.entryState(adminId, "tt0000001")?.favourite).toBe(true);
  });
});

describe("watchlist", () => {
  it("sorts by added, runtime and match with nulls last", () => {
    const connection = new CatalogConnection();
    const matches = new Map([
      ["tt0000001", 60],
      ["tt0000004", 95],
    ]);
    const local = new MoviesLibrary(connection, new MoviesMedia(connection), () => matches);
    try {
      for (const tconst of ["tt0000001", "tt0000002", "tt0000003", "tt0000004"]) {
        local.updateEntry(adminId, tconst, { onWatchlist: true });
      }
      const now = Date.now();
      ["tt0000001", "tt0000002", "tt0000003", "tt0000004"].forEach((tconst, index) => {
        db.update(movieEntries)
          .set({ watchlistAddedAt: now + index })
          .where(eq(movieEntries.tconst, tconst))
          .run();
      });
      const added = local.watchlist(adminId, "added");
      expect(added.items.map((item) => item.tconst)).toEqual(["tt0000004", "tt0000003", "tt0000002", "tt0000001"]);
      expect(added.totalRuntime).toBe(310);
      expect(added.items[0]).toMatchObject({ title: "Delta English", match: 95, backdropPath: "/delta.jpg" });
      expect(local.watchlist(adminId, "runtime").items.map((item) => item.tconst)).toEqual([
        "tt0000002",
        "tt0000004",
        "tt0000001",
        "tt0000003",
      ]);
      expect(local.watchlist(adminId, "match").items.map((item) => item.tconst)).toEqual([
        "tt0000004",
        "tt0000001",
        "tt0000003",
        "tt0000002",
      ]);
      expect(local.watchlist(testerId, "added")).toEqual({ items: [], totalRuntime: 0 });
    } finally {
      connection.close();
    }
  });

  it("falls back to the snapshot when the catalogue lacks a movie", () => {
    library.updateEntry(adminId, "tt0000001", { onWatchlist: true });
    removeTestCatalog();
    movies.connection.reload();
    const { items } = library.watchlist(adminId, "added");
    expect(items[0]).toMatchObject({ tconst: "tt0000001", title: "Alpha", year: 1994, runtime: null, match: null });
  });

  it("sortWatchlist breaks ties by most recently added", () => {
    const item = (tconst: string, addedAt: number, match: number | null): WatchlistItem => ({
      tconst,
      title: tconst,
      originalTitle: tconst,
      year: 2000,
      runtime: 100,
      imdbRating: null,
      imdbVotes: 0,
      genres: [],
      directors: [],
      backdropPath: null,
      posterPath: null,
      addedAt,
      match,
    });
    const sorted = sortWatchlist([item("a", 1, null), item("b", 2, 50), item("c", 3, 50)], "match");
    expect(sorted.map((entry) => entry.tconst)).toEqual(["c", "b", "a"]);
  });
});

describe("watched", () => {
  it("orders by newest watch first, undated last, and pages", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: null, rating: 5 });
    library.addWatch(adminId, "tt0000002", { watchedOn: daysAgo(10) });
    library.addWatch(adminId, "tt0000002", { watchedOn: daysAgo(2) });
    library.addWatch(adminId, "tt0000003", { watchedOn: daysAgo(5) });
    library.addWatch(testerId, "tt0000004", { watchedOn: daysAgo(1) });
    const page = library.watched(adminId, {});
    expect(page.total).toBe(3);
    expect(page.items.map((item) => item.tconst)).toEqual(["tt0000002", "tt0000003", "tt0000001"]);
    expect(page.items[0]).toMatchObject({ lastWatchedOn: daysAgo(2), watchCount: 2, rating: null });
    expect(page.items[2]).toMatchObject({ lastWatchedOn: null, watchCount: 1, rating: 5 });
    const second = library.watched(adminId, { limit: 2, offset: 2 });
    expect(second).toMatchObject({ total: 3 });
    expect(second.items.map((item) => item.tconst)).toEqual(["tt0000001"]);
  });

  it("excludes entries without watches", () => {
    library.updateEntry(adminId, "tt0000001", { onWatchlist: true, rating: 4 });
    expect(library.watched(adminId, {})).toEqual({ items: [], total: 0 });
  });
});

describe("stats", () => {
  it("counts totals, this year, hours, average rating and genres per period", () => {
    library.addWatch(adminId, "tt0000001", { watchedOn: `${year - 1}-06-01`, rating: 5 });
    library.addWatch(adminId, "tt0000002", { watchedOn: thisYear("01-01"), rating: 2 });
    library.addWatch(adminId, "tt0000002", { watchedOn: thisYear("01-01") });
    library.addWatch(adminId, "tt0000004", { watchedOn: null, rating: 4 });
    library.updateEntry(adminId, "tt0000003", { rating: 1 });
    library.addWatch(testerId, "tt0000003", { watchedOn: thisYear("01-01") });

    const all = library.stats(adminId, "all");
    expect(all).toEqual({
      total: 3,
      thisYear: 1,
      hours: Math.round((120 + 90 + 90 + 100) / 60),
      averageRating: 3.7,
      byGenre: [
        { genre: "Drama", count: 3 },
        { genre: "Comedy", count: 1 },
        { genre: "Thriller", count: 1 },
      ],
    });
    const yearly = library.stats(adminId, "year");
    expect(yearly).toEqual({
      total: 3,
      thisYear: 1,
      hours: 3,
      averageRating: 2,
      byGenre: [
        { genre: "Comedy", count: 1 },
        { genre: "Drama", count: 1 },
      ],
    });
    expect(library.stats(testerId, "all")).toMatchObject({ total: 1, averageRating: null, hours: 0 });
  });

  it("limits genres to the top 5", () => {
    createTestCatalog(
      ["A", "B", "C", "D", "E", "F"].map((genre, index) => ({
        tconst: `tt000010${index}`,
        title: genre,
        year: 2000,
        genres: ["Drama", genre],
      })),
    );
    movies.connection.reload();
    for (let index = 0; index < 6; index++) library.addWatch(adminId, `tt000010${index}`, { watchedOn: null });
    const { byGenre } = library.stats(adminId, "all");
    expect(byGenre).toHaveLength(5);
    expect(byGenre[0]).toEqual({ genre: "Drama", count: 6 });
  });
});
