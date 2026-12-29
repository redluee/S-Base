import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { movies } from "../context";
import db from "../db/client";
import { movieEntries } from "../db/schema";
import { today } from "../shared/dates";
import { createTestCatalog, removeTestCatalog } from "../modules/movies/test-catalog";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type {
  MovieEntryResult,
  MovieEntryState,
  MovieFavourite,
  MovieStats,
  MovieStatus,
  MovieSummary,
  MovieWatchedPage,
  MovieWatchlist,
} from "../types/movies";

let admin: string;
let tester: string;

const yesterday = today(new Date(Date.now() - 86_400_000));
const tomorrow = today(new Date(Date.now() + 2 * 86_400_000));

async function json<T>(res: Response | Promise<Response>): Promise<T> {
  return (await (await res).json()) as T;
}

async function expectError(res: Promise<Response>, status: number, error: string) {
  const response = await res;
  expect(response.status).toBe(status);
  expect(await response.json()).toEqual({ error });
}

beforeEach(async () => {
  await setupTestDb();
  db.delete(movieEntries).run();
  admin = await login();
  tester = await login("tester");
  createTestCatalog([
    { tconst: "tt0111161", title: "The Shawshank Redemption", year: 1994, runtime: 142, genres: ["Drama"] },
    { tconst: "tt0068646", title: "The Godfather", year: 1972, runtime: 175, genres: ["Crime", "Drama"] },
  ]);
});

afterEach(() => {
  removeTestCatalog();
  movies.connection.reload();
});

describe("movies library routes", () => {
  it("logs a watch, edits and deletes it", async () => {
    const logged = await call(admin, "POST", "/api/movies/movie/tt0111161/watches", {
      watchedOn: yesterday,
      note: "Hoop",
      rating: 5,
    });
    expect(logged.status).toBe(200);
    const state = (await logged.json()) as MovieEntryState;
    expect(state).toMatchObject({ rating: 5, onWatchlist: false, dismissed: false });
    const watchId = state.watches[0].id;

    const patched = await json<MovieEntryState>(call(admin, "PATCH", `/api/movies/watches/${watchId}`, { note: null }));
    expect(patched.watches[0]).toMatchObject({ watchedOn: yesterday, note: null });

    const removed = await json<MovieEntryResult>(call(admin, "DELETE", `/api/movies/watches/${watchId}`));
    expect(removed.entry).toMatchObject({ rating: 5, watches: [] });
  });

  it("answers { entry: null } once an entry is gone", async () => {
    const state = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: null }),
    );
    const removed = await json<MovieEntryResult>(call(admin, "DELETE", `/api/movies/watches/${state.watches[0].id}`));
    expect(removed).toEqual({ entry: null });
  });

  it("refuses a page that is not a whole number or out of reach", async () => {
    for (const query of ["offset=-1", "offset=1e21", "offset=0.5", "limit=1.5", "limit=0"])
      await expectError(call(admin, "GET", `/api/movies/watched?${query}`), 400, "common.invalidRequest");
    expect((await call(admin, "GET", "/api/movies/watched?limit=20&offset=40")).status).toBe(200);
  });

  it("maps validation failures to their error keys", async () => {
    const path = "/api/movies/movie/tt0111161/watches";
    await expectError(call(admin, "POST", path, { watchedOn: null, rating: 9 }), 400, "movies.invalidRating");
    await expectError(call(admin, "POST", path, { watchedOn: tomorrow }), 400, "movies.invalidDate");
    await expectError(call(admin, "POST", path, { watchedOn: "1700-01-01" }), 400, "movies.invalidDate");
    await expectError(call(admin, "POST", path, { watchedOn: null, note: "x".repeat(501) }), 400, "movies.noteTooLong");
    await expectError(
      call(admin, "PUT", "/api/movies/movie/tt0111161/entry", { rating: 0 }),
      400,
      "movies.invalidRating",
    );
    await expectError(call(admin, "POST", path, { note: "x" }), 400, "common.invalidRequest");
    await expectError(
      call(admin, "POST", "/api/movies/movie/tt0000404/watches", { watchedOn: null }),
      404,
      "movies.notFound",
    );
    await expectError(call(admin, "PATCH", "/api/movies/watches/999999", { note: "x" }), 404, "movies.watchNotFound");
  });

  it("isolates users from each other's watches and lists", async () => {
    const state = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: null, rating: 4 }),
    );
    const watchId = state.watches[0].id;
    await expectError(
      call(tester, "PATCH", `/api/movies/watches/${watchId}`, { note: "x" }),
      404,
      "movies.watchNotFound",
    );
    await expectError(call(tester, "DELETE", `/api/movies/watches/${watchId}`), 404, "movies.watchNotFound");

    await call(admin, "PUT", "/api/movies/movie/tt0068646/entry", { onWatchlist: true });
    expect((await json<MovieWatchlist>(call(tester, "GET", "/api/movies/watchlist"))).items).toEqual([]);
    expect(await json<MovieWatchedPage>(call(tester, "GET", "/api/movies/watched"))).toEqual({ items: [], total: 0 });
    expect((await json<MovieStats>(call(tester, "GET", "/api/movies/stats"))).total).toBe(0);

    const dismissed = await call(tester, "PUT", "/api/movies/movie/tt0111161/dismiss");
    expect(dismissed.status).toBe(200);
    expect((await json<MovieSummary[]>(call(admin, "GET", "/api/movies/hidden"))).length).toBe(0);
    expect((await json<MovieWatchedPage>(call(admin, "GET", "/api/movies/watched"))).total).toBe(1);
  });

  it("serves the watchlist with runtime totals and sort", async () => {
    await call(admin, "PUT", "/api/movies/movie/tt0111161/entry", { onWatchlist: true });
    await call(admin, "PUT", "/api/movies/movie/tt0068646/entry", { onWatchlist: true });
    const list = await json<MovieWatchlist>(call(admin, "GET", "/api/movies/watchlist?sort=runtime"));
    expect(list.totalRuntime).toBe(317);
    expect(list.items.map((item) => item.tconst)).toEqual(["tt0111161", "tt0068646"]);
    expect(list.items[0].match).toBeNull();
  });

  it("dismisses, refuses watched movies and undoes", async () => {
    await call(admin, "POST", "/api/movies/movie/tt0068646/watches", { watchedOn: null });
    await expectError(call(admin, "PUT", "/api/movies/movie/tt0068646/dismiss"), 400, "movies.cannotDismissWatched");

    const state = await json<MovieEntryState>(call(admin, "PUT", "/api/movies/movie/tt0111161/dismiss"));
    expect(state.dismissed).toBe(true);
    const hidden = await json<MovieSummary[]>(call(admin, "GET", "/api/movies/hidden"));
    expect(hidden.map((movie) => movie.tconst)).toEqual(["tt0111161"]);
    expect(await json<MovieEntryResult>(call(admin, "DELETE", "/api/movies/movie/tt0111161/dismiss"))).toEqual({
      entry: null,
    });
  });

  it("favourites watched movies, lists them and clears on the last watch", async () => {
    await expectError(
      call(admin, "PUT", "/api/movies/movie/tt0111161/favourite"),
      400,
      "movies.cannotFavouriteUnwatched",
    );
    const watched = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: yesterday, rating: 5 }),
    );
    const state = await json<MovieEntryState>(call(admin, "PUT", "/api/movies/movie/tt0111161/favourite"));
    expect(state).toMatchObject({ favourite: true, rating: 5 });

    const list = await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"));
    expect(list).toHaveLength(1);
    expect(list[0]).toMatchObject({ tconst: "tt0111161", rating: 5, lastWatchedOn: yesterday });
    expect(typeof list[0].favouritedAt).toBe("number");
    expect((await json<MovieWatchedPage>(call(admin, "GET", "/api/movies/watched"))).items[0].favourite).toBe(true);
    expect((await json<MovieStatus>(call(admin, "GET", "/api/movies/status"))).counts.favourites).toBe(1);

    expect(await json<MovieFavourite[]>(call(tester, "GET", "/api/movies/favourites"))).toEqual([]);
    expect(await json<MovieEntryResult>(call(tester, "DELETE", "/api/movies/movie/tt0111161/favourite"))).toEqual({
      entry: null,
    });
    expect((await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"))).length).toBe(1);

    const removed = await json<MovieEntryResult>(call(admin, "DELETE", "/api/movies/movie/tt0111161/favourite"));
    expect(removed.entry).toMatchObject({ favourite: false, rating: 5 });
    await call(admin, "PUT", "/api/movies/movie/tt0111161/favourite");
    const gone = await json<MovieEntryResult>(call(admin, "DELETE", `/api/movies/watches/${watched.watches[0].id}`));
    expect(gone.entry).toMatchObject({ favourite: false, watches: [] });
    expect(await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"))).toEqual([]);
    await expectError(call(admin, "PUT", "/api/movies/movie/bad/favourite"), 400, "common.invalidRequest");
  });

  it("sets and clears the favourite together with a new watch", async () => {
    const first = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: yesterday, rating: 4, favourite: true }),
    );
    expect(first).toMatchObject({ favourite: true, rating: 4 });
    const [listed] = await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"));
    expect(listed.tconst).toBe("tt0111161");

    const again = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: today(), favourite: true }),
    );
    expect(again.favourite).toBe(true);
    const [kept] = await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"));
    expect(kept.favouritedAt).toBe(listed.favouritedAt);

    const plain = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: null }),
    );
    expect(plain.favourite).toBe(true);

    const cleared = await json<MovieEntryState>(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: null, favourite: false }),
    );
    expect(cleared).toMatchObject({ favourite: false, rating: 4 });
    expect(cleared.watches).toHaveLength(4);
    expect(await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"))).toEqual([]);
  });

  it("rejects a watch with a non-boolean favourite and leaves the library untouched", async () => {
    await expectError(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: yesterday, favourite: "yes" }),
      400,
      "common.invalidRequest",
    );
    await expectError(
      call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: tomorrow, favourite: true }),
      400,
      "movies.invalidDate",
    );
    expect(await json<MovieFavourite[]>(call(admin, "GET", "/api/movies/favourites"))).toEqual([]);
  });

  it("reports stats per period", async () => {
    await call(admin, "POST", "/api/movies/movie/tt0111161/watches", { watchedOn: today(), rating: 4 });
    await call(admin, "POST", "/api/movies/movie/tt0068646/watches", { watchedOn: "2000-01-01", rating: 5 });
    const year = await json<MovieStats>(call(admin, "GET", "/api/movies/stats?period=year"));
    expect(year).toEqual({
      total: 2,
      thisYear: 1,
      hours: 2,
      averageRating: 4,
      byGenre: [{ genre: "Drama", count: 1 }],
    });
    const all = await json<MovieStats>(call(admin, "GET", "/api/movies/stats?period=all"));
    expect(all).toMatchObject({ total: 2, hours: 5, averageRating: 4.5 });
  });
});
