import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { movies } from "../../context";
import { MATCH_PERCENT_MAX, MATCH_PERCENT_MIN, movieDecade, ONBOARDING_MIN_VOTES } from "../../shared/movies";
import { setupTestDb } from "../../test-utils";
import type { MovieRecommendations, Recommendation } from "../../types/movies";
import { RANKED_CACHE_MAX } from "./movies-recommend";
import { clearEntries, LIKED_PROFILE, RECOMMEND_FIXTURE, seedEntries } from "./movies-recommend-fixture";
import { FILTER_GENRE_MIN_MOVIES, filterGenreMinimum } from "./movies-recommend-profile";
import { createTestCatalog, removeTestCatalog } from "./test-catalog";

let userId: number;
let otherId: number;

const all = (result: MovieRecommendations): Recommendation[] => [...(result.top ? [result.top] : []), ...result.items];
const ids = (result: MovieRecommendations) => all(result).map((item) => item.movie.tconst);
const percents = (result: MovieRecommendations) => all(result).map((item) => item.match.percent);
const villeneuve = ["tt0000102", "tt0000103", "tt0000104", "tt0000105"];
const sequels = ["tt0000802", "tt0000803", "tt0000804"];

function expectNonIncreasing(values: number[]): void {
  for (let index = 1; index < values.length; index++) expect(values[index]).toBeLessThanOrEqual(values[index - 1]);
}

beforeEach(async () => {
  ({ adminId: userId, testerId: otherId } = await setupTestDb());
  clearEntries();
  movies.library.bumpLibraryVersion(userId);
  movies.library.bumpLibraryVersion(otherId);
  createTestCatalog(RECOMMEND_FIXTURE);
});

afterEach(() => {
  clearEntries();
  removeTestCatalog();
  movies.connection.reload();
});

describe("recommendations", () => {
  it("ranks a liked director's films above unrelated films", () => {
    seedEntries(userId, LIKED_PROFILE);
    const result = movies.recommend.recommendations(userId, {});
    expect(result.coldStart).toBe(false);
    const list = ids(result);
    const firstFiller = list.findIndex((tconst) => tconst.startsWith("tt09"));
    const firstVilleneuve = list.findIndex((tconst) => villeneuve.includes(tconst));
    expect(firstVilleneuve).toBeGreaterThanOrEqual(0);
    expect(firstFiller === -1 || firstVilleneuve < firstFiller).toBe(true);
  });

  it("returns only percents, no reasons", () => {
    seedEntries(userId, LIKED_PROFILE);
    const result = movies.recommend.recommendations(userId, {});
    expect(Object.keys(result.top?.match ?? {})).toEqual(["percent"]);
    expect(Object.keys(movies.recommend.matchFor(userId, "tt0000103") ?? {})).toEqual(["percent"]);
  });

  it("excludes watched, watchlisted and dismissed films", () => {
    seedEntries(userId, LIKED_PROFILE);
    const list = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    for (const entry of LIKED_PROFILE) expect(list).not.toContain(entry.tconst);
  });

  it("pushes films that share features with low-rated or dismissed films down", () => {
    seedEntries(userId, LIKED_PROFILE);
    const list = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    expect(list).not.toContain("tt0000402");
    expect(list).not.toContain("tt0000502");
    const meh = movies.recommend.matchFor(userId, "tt0000402");
    const liked = movies.recommend.matchFor(userId, "tt0000103");
    expect(meh?.percent ?? 100).toBeLessThan(liked?.percent ?? 0);
  });

  it("gives a user who only rates 4 and 5 a real profile", () => {
    seedEntries(
      userId,
      ["tt0000101", "tt0000201", "tt0000202", "tt0000203", "tt0000301"].map((tconst, index) => ({
        tconst,
        rating: index % 2 === 0 ? 5 : 4,
        watches: 1,
      })),
    );
    const result = movies.recommend.recommendations(userId, { limit: 50 });
    expect(result.coldStart).toBe(false);
    expect(result.items.length).toBeGreaterThan(0);
    expect(ids(result)).toContain("tt0000302");
    expect(result.genres).toContain("Drama");
  });

  it("keeps two films per director and drops the rest", () => {
    seedEntries(userId, LIKED_PROFILE);
    const list = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    expect(list.filter((tconst) => villeneuve.includes(tconst)).length).toBe(2);
  });

  it("keeps the hero and the list in score order", () => {
    seedEntries(userId, LIKED_PROFILE);
    for (const limit of [3, 10, 50]) {
      const result = movies.recommend.recommendations(userId, { limit });
      expect(result.items.length).toBeLessThanOrEqual(limit);
      expectNonIncreasing(percents(result));
    }
    expectNonIncreasing(percents(movies.recommend.recommendations(userId, { genre: "Drama" })).slice(1));
  });

  it("allows at most two films of one franchise", () => {
    seedEntries(userId, [...LIKED_PROFILE, { tconst: "tt0000801", rating: 5, watches: 1 }]);
    const list = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    const found = list.filter((tconst) => sequels.includes(tconst));
    expect(found.length).toBeGreaterThan(0);
    expect(found.length).toBeLessThanOrEqual(2);
  });

  it("skips documentaries unless the user likes them, and short films", () => {
    seedEntries(userId, LIKED_PROFILE);
    const list = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    expect(list).not.toContain("tt0000106");
    expect(list).not.toContain("tt0000107");
    expect(ids(movies.recommend.recommendations(userId, { genre: "Documentary" }))).not.toContain("tt0000106");
    expect(ids(movies.recommend.recommendations(userId, { genre: "Drama", limit: 50 }))).not.toContain("tt0000107");
    seedEntries(otherId, [...LIKED_PROFILE, { tconst: "tt0000108", rating: 5, watches: 1 }]);
    const fan = movies.recommend.recommendations(otherId, { genre: "Documentary" });
    expect(ids(fan)).toContain("tt0000106");
    expect(fan.genres).not.toContain("Documentary");
  });

  it("treats a favourite as the strongest positive signal", () => {
    seedEntries(userId, LIKED_PROFILE);
    seedEntries(
      otherId,
      LIKED_PROFILE.map((entry) => (entry.tconst === "tt0000301" ? { ...entry, favourite: true } : entry)),
    );
    const plain = movies.recommend.matchFor(userId, "tt0000302")?.percent ?? 0;
    const favoured = movies.recommend.matchFor(otherId, "tt0000302")?.percent ?? 0;
    expect(favoured).toBeGreaterThan(plain);
  });

  it("calibrates the top match into the 85 to 97 band and keeps every percent in bounds", () => {
    seedEntries(userId, LIKED_PROFILE);
    const result = movies.recommend.recommendations(userId, { limit: 50 });
    expect(result.top?.match.percent).toBeGreaterThanOrEqual(85);
    expect(result.top?.match.percent).toBeLessThanOrEqual(97);
    for (const percent of percents(result)) {
      expect(percent).toBeGreaterThanOrEqual(MATCH_PERCENT_MIN);
      expect(percent).toBeLessThanOrEqual(MATCH_PERCENT_MAX);
    }
  });

  it("filters by genre, keeps the hero and offers the user's top genres", () => {
    seedEntries(userId, LIKED_PROFILE);
    const unfiltered = movies.recommend.recommendations(userId, {});
    expect(unfiltered.genres.length).toBeGreaterThan(0);
    expect(unfiltered.genres.length).toBeLessThanOrEqual(4);
    expect(unfiltered.genres).toContain("Drama");
    const crime = movies.recommend.recommendations(userId, { genre: "Crime" });
    expect(crime.top?.movie.tconst).toBe(unfiltered.top?.movie.tconst ?? "");
    expect(crime.items.length).toBeGreaterThan(0);
    for (const item of crime.items) expect(item.movie.genres).toContain("Crime");
    expect(crime.genres).toEqual(unfiltered.genres);
  });

  it("only offers filter genres with enough films", () => {
    expect(filterGenreMinimum(20_000)).toBe(FILTER_GENRE_MIN_MOVIES);
    expect(filterGenreMinimum(60)).toBe(3);
  });

  it("keeps the per-user ranking cache bounded", () => {
    seedEntries(userId, LIKED_PROFILE);
    const genres = ["Drama", "Crime", "Thriller", "Mystery", "Sci-Fi", "Romance", "Horror", "Comedy", "Action"];
    for (const genre of [...genres, "Animation", "Adventure", "Western", "Fantasy"]) {
      movies.recommend.recommendations(userId, { genre });
    }
    const internals = movies.recommend as unknown as { profiles: Map<number, { ranked: Map<string, unknown> }> };
    const ranked = internals.profiles.get(userId)?.ranked;
    expect(ranked?.size).toBeLessThanOrEqual(RANKED_CACHE_MAX);
    expect(ranked?.has("")).toBe(true);
  });

  it("adds the cached overview to the hero only", () => {
    createTestCatalog(
      RECOMMEND_FIXTURE.map((movie) =>
        movie.tconst === "tt0000701" || movie.tconst === "tt0000703"
          ? { ...movie, media: { overview: `About ${movie.title}`, status: "found" as const } }
          : movie,
      ),
    );
    movies.connection.reload();
    const result = movies.recommend.recommendations(userId, {});
    expect(result.top?.movie.tconst).toBe("tt0000701");
    expect(result.top?.movie.overview).toBe("About Classic");
    for (const item of result.items) expect("overview" in item.movie).toBe(false);
    seedEntries(userId, LIKED_PROFILE);
    const warm = movies.recommend.recommendations(userId, {});
    expect(warm.top?.movie.overview).toBeNull();
  });

  it("pages one cached ranked list without repeats or gaps, the hero only on the first page", () => {
    seedEntries(userId, LIKED_PROFILE);
    for (const query of [{}, { genre: "Drama" }]) {
      const whole = movies.recommend.recommendations(userId, { ...query, limit: 50 });
      expect(whole.hasMore).toBe(false);
      const paged: string[] = [];
      let offset = 0;
      let page = movies.recommend.recommendations(userId, { ...query, limit: 3 });
      expect(page.top?.movie.tconst).toBe(whole.top?.movie.tconst);
      for (;;) {
        paged.push(...page.items.map((item) => item.movie.tconst));
        if (!page.hasMore) break;
        offset += 3;
        page = movies.recommend.recommendations(userId, { ...query, limit: 3, offset });
        expect(page.top).toBeNull();
      }
      expect(paged).toEqual(whole.items.map((item) => item.movie.tconst));
      expect(paged.length).toBeGreaterThan(3);
      expect(new Set(paged).size).toBe(paged.length);
    }
    const past = movies.recommend.recommendations(userId, { offset: 200 });
    expect(past).toMatchObject({ top: null, items: [], hasMore: false });
  });

  it("keeps paging the list the user started with after a library change", () => {
    seedEntries(userId, LIKED_PROFILE);
    const whole = movies.recommend.recommendations(userId, { limit: 50 });
    const first = movies.recommend.recommendations(userId, { limit: 3 });
    expect(first.listId).toBe(whole.listId);
    const saved = first.items[0].movie.tconst;
    seedEntries(userId, [{ tconst: saved, onWatchlist: true }]);
    const fresh = movies.recommend.recommendations(userId, { limit: 50 });
    expect(fresh.listId).not.toBe(first.listId);
    expect(ids(fresh)).not.toContain(saved);
    const next = movies.recommend.recommendations(userId, { limit: 3, offset: 3, listId: first.listId });
    expect(next.listId).toBe(first.listId);
    expect(next.items.map((item) => item.movie.tconst)).toEqual(
      whole.items.slice(3, 6).map((item) => item.movie.tconst),
    );
    const unknown = movies.recommend.recommendations(userId, { limit: 3, offset: 3, listId: "missing" });
    expect(unknown.listId).toBe(fresh.listId);
  });

  it("pages the cold start list the same way", () => {
    const first = movies.recommend.recommendations(userId, { limit: 4 });
    expect(first.coldStart).toBe(true);
    expect(first.hasMore).toBe(true);
    const second = movies.recommend.recommendations(userId, { limit: 4, offset: 4 });
    expect(second.coldStart).toBe(true);
    expect(second.top).toBeNull();
    const whole = movies.recommend.recommendations(userId, { limit: 8 });
    expect([...first.items, ...second.items].map((item) => item.movie.tconst)).toEqual(
      whole.items.map((item) => item.movie.tconst),
    );
  });

  it("honours the limit", () => {
    seedEntries(userId, LIKED_PROFILE);
    expect(movies.recommend.recommendations(userId, { limit: 3 }).items.length).toBe(3);
  });

  it("starts cold in the strongest genre, matching genres first", () => {
    seedEntries(userId, [
      { tconst: "tt0000201", rating: 5, watches: 1 },
      { tconst: "tt0000702", dismissed: true },
    ]);
    const result = movies.recommend.recommendations(userId, { limit: 10 });
    expect(result.coldStart).toBe(true);
    expect(result.top?.movie.genres).toEqual(expect.arrayContaining(["Drama", "Romance"]));
    for (const item of all(result)) expect(item.movie.genres).toContain("Romance");
    expect(ids(result)).not.toContain("tt0000201");
    expectNonIncreasing(percents(result));
    expect(result.top?.match.percent).toBeGreaterThan(all(result).at(-1)?.match.percent ?? 100);
    expect(movies.recommend.matchFor(userId, "tt0000103")).toBeNull();
    expect(movies.recommend.matchMany(userId, ["tt0000103"]).size).toBe(0);
  });

  it("starts cold across all genres for a new user", () => {
    const result = movies.recommend.recommendations(userId, {});
    expect(result.coldStart).toBe(true);
    expect(result.genres).toEqual([]);
    expect(result.top?.movie.tconst).toBe("tt0000701");
    expect(ids(result)).not.toContain("tt0000106");
    const horror = movies.recommend.recommendations(userId, { genre: "Horror" });
    for (const item of horror.items) expect(item.movie.genres).toContain("Horror");
  });

  it("refreshes the cached profile when the library version changes", () => {
    seedEntries(userId, LIKED_PROFILE);
    const before = ids(movies.recommend.recommendations(userId, { limit: 50 }));
    const target = before.find((tconst) => villeneuve.includes(tconst)) ?? "";
    seedEntries(userId, [{ tconst: target, rating: 5, watches: 1 }]);
    expect(ids(movies.recommend.recommendations(userId, { limit: 50 }))).not.toContain(target);
  });

  it("keeps users apart", () => {
    seedEntries(userId, LIKED_PROFILE);
    const other = movies.recommend.recommendations(otherId, {});
    expect(other.coldStart).toBe(true);
    expect(ids(other)).toContain("tt0000103");
  });
});

describe("matchFor and matchMany", () => {
  it("return the same percent as the recommendation list", () => {
    seedEntries(userId, LIKED_PROFILE);
    const result = movies.recommend.recommendations(userId, { limit: 50 });
    const item = result.items[0];
    expect(movies.recommend.matchFor(userId, item.movie.tconst)?.percent).toBe(item.match.percent);
    const many = movies.recommend.matchMany(userId, [item.movie.tconst, "tt0000601", "tt9999999"]);
    expect(many.get(item.movie.tconst)).toBe(item.match.percent);
    expect(many.get("tt0000601")).toBeGreaterThan(MATCH_PERCENT_MIN);
    expect(many.has("tt9999999")).toBe(false);
    expect(movies.recommend.matchFor(userId, "tt9999999")).toBeNull();
  });

  it("are safe without a catalogue", () => {
    seedEntries(userId, LIKED_PROFILE);
    removeTestCatalog();
    movies.connection.reload();
    expect(movies.recommend.matchFor(userId, "tt0000103")).toBeNull();
    expect(movies.recommend.matchMany(userId, ["tt0000103"]).size).toBe(0);
    expect(() => movies.recommend.recommendations(userId, {})).toThrow("movies.catalogMissing");
  });
});

describe("onboarding", () => {
  it("offers popular unseen films spread over the decades", () => {
    seedEntries(userId, [
      { tconst: "tt0000703", watches: 1 },
      { tconst: "tt0000101", dismissed: true },
    ]);
    const list = movies.recommend.onboarding(userId, 6);
    expect(list.length).toBe(6);
    for (const movie of list) expect(movie.imdbVotes).toBeGreaterThanOrEqual(ONBOARDING_MIN_VOTES);
    const tconsts = list.map((movie) => movie.tconst);
    expect(tconsts).not.toContain("tt0000703");
    expect(tconsts).not.toContain("tt0000101");
    const decades = list.slice(0, 4).map((movie) => movieDecade(movie.year ?? 0));
    expect(new Set(decades).size).toBe(4);
    expect(movies.recommend.onboarding(userId, 30).length).toBeLessThanOrEqual(30);
  });

  it("never offers two films of one franchise in a batch", () => {
    const tconsts = movies.recommend.onboarding(userId, 30).map((movie) => movie.tconst);
    expect(tconsts).toContain("tt0000805");
    expect(tconsts).not.toContain("tt0000806");
  });
});
