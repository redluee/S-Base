import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { movies } from "../context";
import db from "../db/client";
import { movieEntries, movieWatches } from "../db/schema";
import { createTestCatalog, removeTestCatalog, type TestCatalogMovie } from "../modules/movies/test-catalog";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { MovieDetail, MovieSearchPage, MovieSearchResult } from "../types/movies";

let adminId: number;
let testerId: number;
let cookie: string;

const CATALOG: TestCatalogMovie[] = [
  {
    tconst: "tt0000001",
    title: "Perfect Days",
    year: 2023,
    runtime: 124,
    imdbRating: 7.9,
    imdbVotes: 90_000,
    genres: ["Drama"],
    directors: ["Wim Wenders"],
    writers: ["Wim Wenders", "Takuma Takasaki"],
    cast: ["Koji Yakusho", "Tokio Emoto", "Arisa Nakano", "Aoi Yamada", "Yumi Aso", "Sayuri Ishikawa", "Extra Seven"],
    media: { overview: "Hirayama cleans toilets.", language: "ja", backdropPath: "/pd.jpg" },
  },
  {
    tconst: "tt0000002",
    title: "Le Samouraï",
    year: 1967,
    imdbVotes: 60_000,
    genres: ["Crime"],
    directors: ["Jean-Pierre Melville"],
    media: { titleEn: "The Samurai", status: "found" },
  },
  { tconst: "tt0000003", title: "Perfect Blue", year: 1997, imdbVotes: 300_000, genres: ["Animation"] },
  { tconst: "tt0000004", title: "Perfect Sense", year: 2011, imdbVotes: 70_000, genres: ["Drama"] },
  {
    tconst: "tt0000005",
    title: "Amélie",
    originalTitle: "Le fabuleux destin d'Amélie Poulain",
    year: 2001,
    imdbVotes: 800_000,
  },
  { tconst: "tt0000006", title: "Godfather", year: 2022, imdbVotes: 600 },
  { tconst: "tt0000007", title: "The Godfather", year: 1972, imdbVotes: 2_000_000 },
];

function addEntry(userId: number, tconst: string, values: Partial<typeof movieEntries.$inferInsert> = {}) {
  const now = Date.now();
  return db
    .insert(movieEntries)
    .values({ userId, tconst, title: tconst, createdAt: now, updatedAt: now, ...values })
    .returning()
    .get();
}

async function searchPage(q: string, limit?: number, offset?: number): Promise<MovieSearchPage> {
  const params = new URLSearchParams({
    q,
    ...(limit ? { limit: String(limit) } : {}),
    ...(offset !== undefined ? { offset: String(offset) } : {}),
  });
  const res = await call(cookie, "GET", `/api/movies/search?${params}`);
  expect(res.status).toBe(200);
  return (await res.json()) as MovieSearchPage;
}

async function search(q: string, limit?: number): Promise<MovieSearchResult[]> {
  return (await searchPage(q, limit)).items;
}

beforeEach(async () => {
  ({ adminId, testerId } = await setupTestDb());
  db.delete(movieEntries).run();
  cookie = await login();
  createTestCatalog(CATALOG);
  movies.connection.reload();
});

afterEach(() => {
  removeTestCatalog();
  movies.connection.reload();
});

describe("movies search", () => {
  it("prefix-matches titles, original and English titles, ignoring diacritics", async () => {
    expect((await search("perf")).map((movie) => movie.tconst).sort()).toEqual(["tt0000001", "tt0000003", "tt0000004"]);
    expect((await search("samurai")).map((movie) => movie.tconst)).toEqual(["tt0000002"]);
    expect((await search("fabuleux amel")).map((movie) => movie.tconst)).toEqual(["tt0000005"]);
    expect((await search("perfect days"))[0]).toMatchObject({
      tconst: "tt0000001",
      title: "Perfect Days",
      year: 2023,
      directors: ["Wim Wenders"],
      backdropPath: "/pd.jpg",
      watched: false,
      onWatchlist: false,
    });
  });

  it("orders equally relevant hits by votes and respects the limit", async () => {
    const results = await search("perfect");
    expect(results.map((movie) => movie.tconst)).toEqual(["tt0000003", "tt0000001", "tt0000004"]);
    expect(await search("perfect", 2)).toHaveLength(2);
    expect((await searchPage("godf")).hasMore).toBe(false);
  });

  it("pages with offset and hasMore without repeating or skipping hits", async () => {
    const first = await searchPage("perfect", 2);
    expect(first.hasMore).toBe(true);
    const second = await searchPage("perfect", 2, 2);
    expect(second.hasMore).toBe(false);
    expect([...first.items, ...second.items].map((movie) => movie.tconst)).toEqual([
      "tt0000003",
      "tt0000001",
      "tt0000004",
    ]);
    expect(await searchPage("perfect", 2, 10)).toEqual({ items: [], hasMore: false });
    for (const offset of ["-1", "201", "x"]) {
      expect((await call(cookie, "GET", `/api/movies/search?q=perfect&offset=${offset}`)).status).toBe(400);
    }
    expect((await search("godf")).map((movie) => movie.tconst)).toEqual(["tt0000007", "tt0000006"]);
  });

  it("treats FTS syntax in the query as plain text", async () => {
    for (const q of [
      '"',
      "perfect OR blue",
      "NEAR(perfect blue)",
      "title:perfect",
      "*",
      "-perfect",
      "perfect)",
      "'; DROP",
    ]) {
      const res = await call(cookie, "GET", `/api/movies/search?q=${encodeURIComponent(q)}`);
      expect(res.status).toBe(200);
    }
    expect(await search('"*^')).toEqual([]);
    expect((await search("perfect OR blue")).map((movie) => movie.tconst)).toEqual([]);
    expect((await search("title:perfect")).map((movie) => movie.tconst)).toEqual([]);
  });

  it("flags only the current user's watched and watchlisted movies", async () => {
    const watched = addEntry(adminId, "tt0000001", { rating: 5 });
    db.insert(movieWatches).values({ entryId: watched.id, watchedOn: "2026-01-01", createdAt: Date.now() }).run();
    addEntry(adminId, "tt0000003", { onWatchlist: true, watchlistAddedAt: Date.now() });
    const other = addEntry(testerId, "tt0000004", { onWatchlist: true, watchlistAddedAt: Date.now() });
    db.insert(movieWatches).values({ entryId: other.id, watchedOn: null, createdAt: Date.now() }).run();

    const flags = Object.fromEntries(
      (await search("perfect")).map((movie) => [movie.tconst, [movie.watched, movie.onWatchlist, movie.favourite]]),
    );
    expect(flags).toEqual({
      tt0000001: [true, false, false],
      tt0000003: [false, true, false],
      tt0000004: [false, false, false],
    });
    db.update(movieEntries).set({ favouriteAt: Date.now() }).where(eq(movieEntries.id, watched.id)).run();
    expect((await search("perfect days"))[0].favourite).toBe(true);
  });

  it("answers 503 catalogMissing without a catalogue", async () => {
    removeTestCatalog();
    movies.connection.reload();
    const res = await call(cookie, "GET", "/api/movies/search?q=perfect");
    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ error: "movies.catalogMissing" });
  });
});

describe("movie detail", () => {
  it("returns the summary with overview, language, writers and the top six cast", async () => {
    const res = await call(cookie, "GET", "/api/movies/movie/tt0000001");
    expect(res.status).toBe(200);
    const detail = (await res.json()) as MovieDetail;
    expect(detail).toMatchObject({
      tconst: "tt0000001",
      title: "Perfect Days",
      runtime: 124,
      genres: ["Drama"],
      overview: "Hirayama cleans toilets.",
      language: "ja",
      writers: ["Wim Wenders", "Takuma Takasaki"],
      entry: null,
      match: null,
    });
    expect(detail.cast).toEqual([
      "Koji Yakusho",
      "Tokio Emoto",
      "Arisa Nakano",
      "Aoi Yamada",
      "Yumi Aso",
      "Sayuri Ishikawa",
    ]);
  });

  it("includes the current user's entry and never another user's", async () => {
    const mine = addEntry(adminId, "tt0000002", { rating: 4 });
    db.insert(movieWatches).values({ entryId: mine.id, watchedOn: "2025-06-01", note: "Cool", createdAt: 1 }).run();
    addEntry(testerId, "tt0000001", { rating: 1, onWatchlist: true, watchlistAddedAt: 5 });

    const detail = (await (await call(cookie, "GET", "/api/movies/movie/tt0000002")).json()) as MovieDetail;
    expect(detail.title).toBe("The Samurai");
    expect(detail.originalTitle).toBe("Le Samouraï");
    expect(detail.entry).toMatchObject({ rating: 4, onWatchlist: false, dismissed: false });
    expect(detail.entry?.watches).toEqual([
      { id: expect.any(Number), watchedOn: "2025-06-01", note: "Cool", createdAt: 1 },
    ]);

    const other = (await (await call(cookie, "GET", "/api/movies/movie/tt0000001")).json()) as MovieDetail;
    expect(other.entry).toBeNull();
  });

  it("answers 404 notFound for an unknown movie and 503 without a catalogue", async () => {
    const res = await call(cookie, "GET", "/api/movies/movie/tt9999999");
    expect(res.status).toBe(404);
    expect(await res.json()).toEqual({ error: "movies.notFound" });
    removeTestCatalog();
    movies.connection.reload();
    const missing = await call(cookie, "GET", "/api/movies/movie/tt0000001");
    expect(missing.status).toBe(503);
    expect(await missing.json()).toEqual({ error: "movies.catalogMissing" });
  });
});
