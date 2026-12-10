import { Database } from "bun:sqlite";
import { afterAll, beforeAll, expect, it } from "bun:test";
import { renameSync, rmSync } from "fs";
import { movies } from "../../context";
import { MOVIES_CATALOG_PATH } from "../../db/paths";
import { setupTestDb } from "../../test-utils";
import { createCatalogSchema } from "./catalog-schema";
import { clearEntries, type FixtureEntry, seedEntries } from "./movies-recommend-fixture";
import { removeTestCatalog } from "./test-catalog";

const MOVIES = 50_000;
const ENTRIES = 500;
const GENRES = [
  "Drama",
  "Comedy",
  "Action",
  "Thriller",
  "Horror",
  "Romance",
  "Crime",
  "Sci-Fi",
  "Animation",
  "Mystery",
];

function random(seed: number): () => number {
  let state = seed;
  return () => {
    state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
    return state / 2 ** 32;
  };
}

function buildLargeCatalog(path: string): void {
  const next = random(42);
  const skewed = (size: number) => Math.floor(size * next() ** 2.2);
  const tmp = `${path}.tmp`;
  rmSync(tmp, { force: true });
  const sqlite = new Database(tmp);
  createCatalogSchema(sqlite);
  const movie = sqlite.prepare("INSERT INTO movies VALUES (?, ?, ?, ?, ?, ?, ?)");
  const genre = sqlite.prepare("INSERT OR IGNORE INTO movie_genres VALUES (?, ?)");
  const credit = sqlite.prepare("INSERT OR IGNORE INTO movie_people VALUES (?, ?, ?, ?)");
  const person = sqlite.prepare("INSERT INTO people VALUES (?, ?)");
  sqlite.transaction(() => {
    for (let id = 0; id < 80_000; id++) person.run(`nm${String(id).padStart(7, "0")}`, `Person ${id}`);
    for (let index = 0; index < MOVIES; index++) {
      const tconst = `tt${String(index + 1).padStart(7, "0")}`;
      const votes = Math.round(500 * Math.exp(next() * 8));
      movie.run(tconst, `Movie ${index}`, `Movie ${index}`, 1930 + Math.floor(next() * 95), 90, 4 + next() * 5, votes);
      for (let g = 0; g < 1 + Math.floor(next() * 3); g++) genre.run(tconst, GENRES[skewed(GENRES.length)]);
      credit.run(tconst, `nm${String(skewed(15_000)).padStart(7, "0")}`, "director", 1);
      credit.run(tconst, `nm${String(skewed(15_000) + 15_000).padStart(7, "0")}`, "writer", 1);
      for (let order = 1; order <= 6; order++) {
        credit.run(tconst, `nm${String(skewed(50_000) + 30_000).padStart(7, "0")}`, "actor", order);
      }
    }
  })();
  sqlite.run("ANALYZE");
  sqlite.close();
  renameSync(tmp, path);
}

let userId: number;

beforeAll(async () => {
  ({ adminId: userId } = await setupTestDb());
  clearEntries();
  buildLargeCatalog(MOVIES_CATALOG_PATH);
  movies.connection.reload();
});

afterAll(() => {
  clearEntries();
  removeTestCatalog();
  movies.connection.reload();
});

it("recommends for 500 entries on a 50k-movie catalogue within budget", () => {
  const next = random(7);
  const entries: FixtureEntry[] = [];
  const used = new Set<number>();
  while (entries.length < ENTRIES) {
    const index = 1 + Math.floor(next() * MOVIES);
    if (used.has(index)) continue;
    used.add(index);
    const tconst = `tt${String(index).padStart(7, "0")}`;
    const roll = next();
    if (roll < 0.7) entries.push({ tconst, watches: 1, rating: next() < 0.8 ? 1 + Math.floor(next() * 5) : null });
    else if (roll < 0.9) entries.push({ tconst, onWatchlist: true });
    else entries.push({ tconst, dismissed: true });
  }
  seedEntries(userId, entries);

  const coldStarted = performance.now();
  const first = movies.recommend.recommendations(userId, {});
  const coldMs = performance.now() - coldStarted;

  movies.library.bumpLibraryVersion(userId);
  const warmStarted = performance.now();
  movies.recommend.recommendations(userId, {});
  const warmMs = performance.now() - warmStarted;

  const genreStarted = performance.now();
  movies.recommend.recommendations(userId, { genre: first.genres[1] ?? "Drama" });
  const genreMs = performance.now() - genreStarted;

  console.info(
    `recommender perf: first ${coldMs.toFixed(0)} ms, rebuilt profile ${warmMs.toFixed(0)} ms, genre ${genreMs.toFixed(0)} ms, top ${first.top?.match.percent}%`,
  );
  expect(first.coldStart).toBe(false);
  expect(first.items.length).toBeGreaterThan(10);
  expect(warmMs).toBeLessThan(1000);
  expect(genreMs).toBeLessThan(1000);
}, 60_000);
