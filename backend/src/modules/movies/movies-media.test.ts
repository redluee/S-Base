import { afterEach, describe, expect, it } from "bun:test";
import { mkdtempSync, rmSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { CatalogConnection } from "./catalog-db";
import { ERROR_RECHECK_MS, MISSING_RECHECK_MS, MoviesMedia } from "./movies-media";
import { parseFindResponse, retryAfterMs, tmdbFindRequest } from "./movies-media-tmdb";
import { createTestCatalog, type TestCatalogMovie } from "./test-catalog";

const dirs: string[] = [];
const connections: CatalogConnection[] = [];

afterEach(() => {
  for (const connection of connections.splice(0)) connection.close();
  for (const dir of dirs.splice(0)) rmSync(dir, { recursive: true, force: true });
});

function catalog(movies: TestCatalogMovie[]): CatalogConnection {
  const dir = mkdtempSync(join(tmpdir(), "movies-media-"));
  dirs.push(dir);
  const path = createTestCatalog(movies, { path: join(dir, "catalog.db") });
  const connection = new CatalogConnection(path, 0);
  connections.push(connection);
  return connection;
}

interface Call {
  url: string;
  headers: Record<string, string>;
}

function tmdbFetch(handler: (tconst: string, attempt: number) => Response | Promise<Response>) {
  const calls: Call[] = [];
  const attempts = new Map<string, number>();
  const fetcher = async (url: string, init?: RequestInit) => {
    calls.push({ url, headers: (init?.headers ?? {}) as Record<string, string> });
    const tconst = new URL(url).pathname.split("/").pop() ?? "";
    const attempt = (attempts.get(tconst) ?? 0) + 1;
    attempts.set(tconst, attempt);
    return handler(tconst, attempt);
  };
  return { fetcher, calls };
}

const found = (title: string, extra: Record<string, unknown> = {}) =>
  Response.json({
    movie_results: [
      {
        id: 42,
        title,
        overview: `About ${title}`,
        original_language: "ja",
        backdrop_path: "/b.jpg",
        poster_path: "/p.jpg",
        ...extra,
      },
    ],
  });
const none = () => Response.json({ movie_results: [], tv_results: [] });

function ftsHits(connection: CatalogConnection, query: string): string[] {
  return (
    connection
      .sqlite()
      ?.query<{ tconst: string }, [string]>(
        "SELECT r.tconst FROM movies_fts JOIN movies_fts_rows r ON r.id = movies_fts.rowid WHERE movies_fts MATCH ?",
      )
      .all(query)
      .map((row) => row.tconst) ?? []
  );
}

describe("TMDB request", () => {
  it("prefers the bearer token and falls back to api_key", () => {
    const both = tmdbFindRequest("tt0000001", { apiKey: "key", readToken: "token" });
    expect(both.url).toBe("https://api.themoviedb.org/3/find/tt0000001?external_source=imdb_id&language=en-US");
    expect(both.init.headers).toMatchObject({ authorization: "Bearer token" });
    const key = tmdbFindRequest("tt0000001", { apiKey: "key" });
    expect(new URL(key.url).searchParams.get("api_key")).toBe("key");
    expect(key.init.headers).not.toHaveProperty("authorization");
  });

  it("parses find responses and Retry-After", () => {
    expect(parseFindResponse({ movie_results: [] })).toEqual({ kind: "missing" });
    expect(parseFindResponse(null)).toEqual({ kind: "error" });
    expect(parseFindResponse({ movie_results: [{ id: 1, title: "X", overview: "", backdrop_path: null }] })).toEqual({
      kind: "found",
      movie: { tmdbId: 1, titleEn: "X", overview: null, language: null, backdropPath: null, posterPath: null },
    });
    expect(retryAfterMs("3")).toBe(3000);
    expect(retryAfterMs(null)).toBe(2000);
  });
});

describe("MoviesMedia", () => {
  it("is disabled without credentials and then only reads the cache", async () => {
    const connection = catalog([{ tconst: "tt0000001", title: "A", year: 2000, media: { titleEn: "A en" } }]);
    const { fetcher, calls } = tmdbFetch(() => found("x"));
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: {} });
    expect(media.enabled()).toBe(false);
    expect((await media.lookup("tt0000001"))?.titleEn).toBe("A en");
    media.queueMissing(["tt0000001"]);
    await media.whenIdle();
    expect(calls).toHaveLength(0);
  });

  it("looks up, stores found/missing/error and keeps the FTS English title in sync", async () => {
    const connection = catalog([
      { tconst: "tt0000001", title: "Shoplifters", originalTitle: "Manbiki kazoku", year: 2018 },
      { tconst: "tt0000002", title: "Nothing", year: 2001 },
      { tconst: "tt0000003", title: "Broken", year: 2002 },
    ]);
    const { fetcher, calls } = tmdbFetch((tconst) =>
      tconst === "tt0000001"
        ? found("Family Thieves")
        : tconst === "tt0000002"
          ? none()
          : new Response("", { status: 500 }),
    );
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    expect(await media.lookup("tt0000001")).toMatchObject({
      status: "found",
      tmdbId: 42,
      titleEn: "Family Thieves",
      overview: "About Family Thieves",
      language: "ja",
      backdropPath: "/b.jpg",
      posterPath: "/p.jpg",
    });
    expect((await media.lookup("tt0000002"))?.status).toBe("missing");
    expect((await media.lookup("tt0000003"))?.status).toBe("error");
    expect(ftsHits(connection, '"thieves"*')).toEqual(["tt0000001"]);
    expect(ftsHits(connection, '"manbiki"*')).toEqual(["tt0000001"]);
    expect(calls).toHaveLength(3);
    await media.lookup("tt0000001");
    await media.lookup("tt0000002");
    await media.lookup("tt0000003");
    expect(calls).toHaveLength(3);
  });

  it("rechecks missing rows after 30 days and errors after a day, never downgrading found", async () => {
    let now = 1_000_000_000_000;
    const connection = catalog([
      { tconst: "tt0000001", title: "Gone", year: 2000, media: { status: "missing", checkedAt: now } },
      { tconst: "tt0000002", title: "Err", year: 2000, media: { status: "error", checkedAt: now } },
      { tconst: "tt0000003", title: "Ok", year: 2000, media: { status: "found", titleEn: "Ok", checkedAt: 1 } },
    ]);
    const { fetcher, calls } = tmdbFetch((tconst) => (tconst === "tt0000001" ? found("Back") : found("Fixed")));
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { readToken: "t" }, now: () => now });
    now += ERROR_RECHECK_MS - 1;
    await media.lookup("tt0000001");
    await media.lookup("tt0000002");
    expect(calls).toHaveLength(0);
    now += 2;
    expect((await media.lookup("tt0000002"))?.titleEn).toBe("Fixed");
    expect((await media.lookup("tt0000001"))?.status).toBe("missing");
    now += MISSING_RECHECK_MS;
    expect((await media.lookup("tt0000001"))?.titleEn).toBe("Back");
    await media.lookup("tt0000003");
    expect(calls.map((call) => call.url.includes("tt0000003"))).not.toContain(true);
    expect(calls[0].headers.authorization).toBe("Bearer t");
  });

  it("returns the movie without media when TMDB is slow, and stores the answer later", async () => {
    const connection = catalog([{ tconst: "tt0000001", title: "Slow", year: 2000 }]);
    const { fetcher } = tmdbFetch(async () => {
      await Bun.sleep(80);
      return found("Slow en");
    });
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    expect(await media.lookup("tt0000001", 10)).toBeNull();
    await media.whenIdle();
    expect(media.cached("tt0000001")?.titleEn).toBe("Slow en");
  });

  it("never throws when fetch rejects", async () => {
    const connection = catalog([{ tconst: "tt0000001", title: "X", year: 2000 }]);
    const media = new MoviesMedia(connection, {
      fetch: async () => {
        throw new Error("offline");
      },
      credentials: { apiKey: "k" },
    });
    expect((await media.lookup("tt0000001"))?.status).toBe("error");
  });

  it("queues missing movies once, with at most four requests at a time", async () => {
    const movies = Array.from({ length: 10 }, (_, index) => ({
      tconst: `tt${String(index + 1).padStart(7, "0")}`,
      title: `M${index}`,
      year: 2000,
    }));
    movies[0] = { ...movies[0], media: { titleEn: "Known" } } as (typeof movies)[number];
    const connection = catalog(movies);
    let active = 0;
    let peak = 0;
    const { fetcher, calls } = tmdbFetch(async (tconst) => {
      active++;
      peak = Math.max(peak, active);
      await Bun.sleep(5);
      active--;
      return found(`${tconst} en`);
    });
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    const tconsts = movies.map((movie) => movie.tconst);
    media.queueMissing(tconsts);
    media.queueMissing(tconsts);
    await media.whenIdle();
    expect(calls).toHaveLength(9);
    expect(peak).toBeLessThanOrEqual(4);
    expect(peak).toBeGreaterThan(1);
    media.queueMissing(tconsts);
    await media.whenIdle();
    expect(calls).toHaveLength(9);
  });

  it("pauses the background queue on 429 and retries after Retry-After", async () => {
    const connection = catalog([
      { tconst: "tt0000001", title: "A", year: 2000 },
      { tconst: "tt0000002", title: "B", year: 2000 },
    ]);
    const times: number[] = [];
    const { fetcher, calls } = tmdbFetch((tconst, attempt) => {
      times.push(Date.now());
      if (tconst === "tt0000001" && attempt === 1)
        return new Response("", { status: 429, headers: { "retry-after": "0.1" } });
      return found(`${tconst} en`);
    });
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    media.queueMissing(["tt0000001"]);
    await Bun.sleep(10);
    expect(media.backoff.paused()).toBe(true);
    media.queueMissing(["tt0000002"]);
    expect(await media.lookup("tt0000002")).toBeNull();
    expect(calls).toHaveLength(1);
    await media.whenIdle();
    expect(calls).toHaveLength(3);
    expect(times[1] - times[0]).toBeGreaterThanOrEqual(90);
    expect(media.cached("tt0000001")?.titleEn).toBe("tt0000001 en");
    expect(media.cached("tt0000002")?.titleEn).toBe("tt0000002 en");
  });

  it("shares the bulk back-off with the background queue", async () => {
    const connection = catalog([{ tconst: "tt0000001", title: "A", year: 2000 }]);
    const { fetcher, calls } = tmdbFetch(() => found("A en"));
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    media.backoff.pause(80);
    const started = Date.now();
    media.queueMissing(["tt0000001"]);
    expect(calls).toHaveLength(0);
    await media.whenIdle();
    expect(calls).toHaveLength(1);
    expect(Date.now() - started).toBeGreaterThanOrEqual(70);
  });

  it("enriches in bulk by votes, honouring 429 Retry-After and the concurrency cap", async () => {
    const connection = catalog([
      { tconst: "tt0000001", title: "Low", year: 2000, imdbVotes: 600 },
      { tconst: "tt0000002", title: "High", year: 2000, imdbVotes: 900_000 },
      { tconst: "tt0000003", title: "Mid", year: 2000, imdbVotes: 50_000 },
      { tconst: "tt0000004", title: "Done", year: 2000, imdbVotes: 1_000_000, media: { titleEn: "Done" } },
    ]);
    const { fetcher, calls } = tmdbFetch((tconst, attempt) => {
      if (tconst === "tt0000002" && attempt === 1)
        return new Response("", { status: 429, headers: { "retry-after": "0" } });
      return tconst === "tt0000003" ? none() : found(`${tconst} en`);
    });
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    const progress: number[] = [];
    const result = await media.enrichBulk({ limit: 2, concurrency: 1, onProgress: (done) => progress.push(done) });
    expect(result).toEqual({ checked: 2, found: 1, missing: 1, errors: 0 });
    expect(progress).toEqual([1, 2]);
    expect(calls.map((call) => new URL(call.url).pathname.split("/").pop())).toEqual([
      "tt0000002",
      "tt0000002",
      "tt0000003",
    ]);
    const rest = await media.enrichBulk({ limit: 10 });
    expect(rest.checked).toBe(1);
    expect(media.cached("tt0000001")?.status).toBe("found");
  });

  it("limits bulk requests to the given rate", async () => {
    const movies = Array.from({ length: 6 }, (_, index) => ({
      tconst: `tt${String(index + 1).padStart(7, "0")}`,
      title: `M${index}`,
      year: 2000,
    }));
    const connection = catalog(movies);
    const { fetcher } = tmdbFetch(() => none());
    const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { apiKey: "k" } });
    const started = Date.now();
    await media.enrichBulk({ limit: 6, requestsPerSecond: 100 });
    expect(Date.now() - started).toBeGreaterThanOrEqual(45);
  });
});
