import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { movies } from "../context";
import {
  clearEntries,
  LIKED_PROFILE,
  RECOMMEND_FIXTURE,
  seedEntries,
} from "../modules/movies/movies-recommend-fixture";
import { createTestCatalog, removeTestCatalog } from "../modules/movies/test-catalog";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import type { MovieRecommendations, MovieSummary } from "../types/movies";

let adminId: number;
let testerId: number;
let admin: string;
let tester: string;

const ids = (result: MovieRecommendations) =>
  [...(result.top ? [result.top] : []), ...result.items].map((item) => item.movie.tconst);

beforeEach(async () => {
  ({ adminId, testerId } = await setupTestDb());
  clearEntries();
  movies.library.bumpLibraryVersion(adminId);
  movies.library.bumpLibraryVersion(testerId);
  createTestCatalog(RECOMMEND_FIXTURE);
  admin = await login();
  tester = await login("tester");
});

afterEach(() => {
  clearEntries();
  removeTestCatalog();
  movies.connection.reload();
});

describe("GET /api/movies/recommendations", () => {
  it("returns structured recommendations for the current user", async () => {
    seedEntries(adminId, LIKED_PROFILE);
    const res = await call(admin, "GET", "/api/movies/recommendations?limit=5");
    expect(res.status).toBe(200);
    const body = (await res.json()) as MovieRecommendations;
    expect(body.coldStart).toBe(false);
    expect(body.top?.movie.title).toBeString();
    expect(body.top?.match.percent).toBeGreaterThan(0);
    expect(body.items.length).toBe(5);
    expect(body.genres.length).toBeLessThanOrEqual(4);
    for (const entry of LIKED_PROFILE) expect(ids(body)).not.toContain(entry.tconst);
  });

  it("filters by genre", async () => {
    seedEntries(adminId, LIKED_PROFILE);
    const res = await call(admin, "GET", "/api/movies/recommendations?genre=Crime");
    const body = (await res.json()) as MovieRecommendations;
    for (const item of body.items) expect(item.movie.genres).toContain("Crime");
  });

  it("keeps users' libraries apart", async () => {
    seedEntries(adminId, LIKED_PROFILE);
    seedEntries(testerId, [{ tconst: "tt0000103", rating: 5, watches: 1 }]);
    const adminBody = (await (
      await call(admin, "GET", "/api/movies/recommendations?limit=50")
    ).json()) as MovieRecommendations;
    const testerBody = (await (
      await call(tester, "GET", "/api/movies/recommendations?limit=50")
    ).json()) as MovieRecommendations;
    expect(adminBody.coldStart).toBe(false);
    expect(ids(adminBody)).toContain("tt0000103");
    expect(testerBody.coldStart).toBe(true);
    expect(ids(testerBody)).not.toContain("tt0000103");
    expect(ids(testerBody)).toContain("tt0000701");
  });

  it("validates the query", async () => {
    for (const query of ["limit=0", "limit=51", "limit=abc", "genre=", "offset=-1", "offset=201", "offset=x"]) {
      const res = await call(admin, "GET", `/api/movies/recommendations?${query}`);
      expect(res.status).toBe(400);
      expect(await res.json()).toEqual({ error: "common.invalidRequest" });
    }
  });

  it("rejects genres outside the IMDb list", async () => {
    for (const genre of ["Nope", "drama", "Crime%20"]) {
      const res = await call(admin, "GET", `/api/movies/recommendations?genre=${genre}`);
      expect(res.status).toBe(400);
      expect(await res.json()).toEqual({ error: "movies.invalidGenre" });
    }
  });

  it("answers 503 without a catalogue", async () => {
    removeTestCatalog();
    movies.connection.reload();
    const res = await call(admin, "GET", "/api/movies/recommendations");
    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ error: "movies.catalogMissing" });
  });

  it("requires a session", async () => {
    expect((await call("", "GET", "/api/movies/recommendations")).status).toBe(401);
  });
});

describe("GET /api/movies/onboarding", () => {
  it("offers popular films the current user has not seen or dismissed", async () => {
    seedEntries(adminId, [
      { tconst: "tt0000703", watches: 1 },
      { tconst: "tt0000702", dismissed: true },
    ]);
    const adminList = (await (await call(admin, "GET", "/api/movies/onboarding?limit=30")).json()) as MovieSummary[];
    const testerList = (await (await call(tester, "GET", "/api/movies/onboarding?limit=30")).json()) as MovieSummary[];
    const adminIds = adminList.map((movie) => movie.tconst);
    expect(adminIds).not.toContain("tt0000703");
    expect(adminIds).not.toContain("tt0000702");
    expect(testerList.map((movie) => movie.tconst)).toContain("tt0000703");
    expect(testerList.length).toBe(adminList.length + 2);
  });

  it("validates the limit", async () => {
    expect((await call(admin, "GET", "/api/movies/onboarding?limit=31")).status).toBe(400);
    const res = await call(admin, "GET", "/api/movies/onboarding?limit=2");
    expect(((await res.json()) as MovieSummary[]).length).toBe(2);
  });
});
