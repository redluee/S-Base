import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { grantModule, revokeModule } from "../auth/modules";
import { movies } from "../context";
import db from "../db/client";
import { movieEntries, movieWatches, modules } from "../db/schema";
import { createTestCatalog, removeTestCatalog } from "../modules/movies/test-catalog";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { MovieStatus } from "../types/movies";

let adminId: number;
let testerId: number;
let cookie: string;

function addEntry(userId: number, tconst: string, values: Partial<typeof movieEntries.$inferInsert> = {}) {
  const now = Date.now();
  return db
    .insert(movieEntries)
    .values({ userId, tconst, title: tconst, createdAt: now, updatedAt: now, ...values })
    .returning()
    .get();
}

beforeEach(async () => {
  ({ adminId, testerId } = await setupTestDb());
  db.delete(movieEntries).run();
  cookie = await login();
});

afterEach(() => {
  removeTestCatalog();
  movies.connection.reload();
});

describe("movies routes", () => {
  it("requires the movies permission", async () => {
    const moduleId = db.select().from(modules).where(eq(modules.moduleName, "movies")).get()?.moduleId ?? 0;
    expect(moduleId).toBeGreaterThan(0);
    revokeModule(adminId, moduleId);
    try {
      const res = await call(cookie, "GET", "/api/movies/status");
      expect(res.status).toBe(403);
      expect(await res.json()).toEqual({ error: "common.forbidden" });
    } finally {
      grantModule(adminId, moduleId);
    }
    expect((await call("", "GET", "/api/movies/status")).status).toBe(401);
  });

  it("reports a missing catalogue and the user's counts", async () => {
    const watched = addEntry(adminId, "tt0000001", { rating: 4 });
    db.insert(movieWatches).values({ entryId: watched.id, watchedOn: null, createdAt: Date.now() }).run();
    addEntry(adminId, "tt0000002", { onWatchlist: true, watchlistAddedAt: Date.now() });
    addEntry(adminId, "tt0000003", { dismissedAt: Date.now() });
    addEntry(testerId, "tt0000004", { onWatchlist: true, watchlistAddedAt: Date.now() });

    const res = await call(cookie, "GET", "/api/movies/status");
    expect(res.status).toBe(200);
    expect((await res.json()) as MovieStatus).toEqual({
      catalog: null,
      tmdb: false,
      counts: { watched: 1, watchlist: 1, hidden: 1, favourites: 0 },
    });
  });

  it("reports the catalogue once it exists", async () => {
    createTestCatalog(
      [
        { tconst: "tt0111161", title: "The Shawshank Redemption", year: 1994, genres: ["Drama"] },
        { tconst: "tt0068646", title: "The Godfather", year: 1972, genres: ["Crime", "Drama"] },
      ],
      { importedAt: "2026-12-01T03:00:00.000Z" },
    );
    const status = (await (await call(cookie, "GET", "/api/movies/status")).json()) as MovieStatus;
    expect(status.catalog).toEqual({ importedAt: "2026-12-01T03:00:00.000Z", movies: 2, schemaVersion: 1 });
    expect(status.counts).toEqual({ watched: 0, watchlist: 0, hidden: 0, favourites: 0 });
  });

  it("validates params and queries with the route schemas", async () => {
    expect((await call(cookie, "GET", "/api/movies/movie/nm0000001")).status).toBe(400);
    expect((await call(cookie, "GET", "/api/movies/search?q=")).status).toBe(400);
    expect((await call(cookie, "GET", "/api/movies/search?q=a&limit=26")).status).toBe(400);
    expect((await call(cookie, "GET", "/api/movies/watchlist?sort=title")).status).toBe(400);
    expect((await call(cookie, "GET", "/api/movies/stats?period=month")).status).toBe(400);
    const bad = await call(cookie, "PUT", "/api/movies/movie/tt0111161/entry", { onWatchlist: "yes" });
    expect(bad.status).toBe(400);
    expect(await bad.json()).toEqual({ error: "common.invalidRequest" });
  });
});
