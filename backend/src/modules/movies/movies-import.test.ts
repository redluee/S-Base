import { afterEach, describe, expect, it } from "bun:test";
import { Database } from "bun:sqlite";
import { existsSync, mkdtempSync, rmSync, writeFileSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { CatalogConnection } from "./catalog-db";
import {
  type DatasetSource,
  type ImdbDataset,
  MoviesImporter,
  MoviesImportError,
  parseTsvValue,
  tsvRows,
} from "./movies-import";
import { createTestCatalog } from "./test-catalog";

const dirs: string[] = [];

function tempDir(): string {
  const dir = mkdtempSync(join(tmpdir(), "movies-import-"));
  dirs.push(dir);
  return dir;
}

afterEach(() => {
  for (const dir of dirs.splice(0)) rmSync(dir, { recursive: true, force: true });
});

const tsv = (rows: string[][]) => `${rows.map((row) => row.join("\t")).join("\n")}\n`;

const DATASETS: Record<ImdbDataset, string[][]> = {
  "title.ratings": [
    ["tconst", "averageRating", "numVotes"],
    ["tt0000001", "8.1", "12000"],
    ["tt0000002", "7.0", "900"],
    ["tt0000003", "6.5", "100"],
    ["tt0000004", "9.0", "50000"],
    ["tt0000005", "5.0", "4000"],
    ["tt0000006", "7.7", "3000"],
  ],
  "title.basics": [
    [
      "tconst",
      "titleType",
      "primaryTitle",
      "originalTitle",
      "isAdult",
      "startYear",
      "endYear",
      "runtimeMinutes",
      "genres",
    ],
    ["tt0000001", "movie", "Perfect Days", "Perfect Days", "0", "2023", "\\N", "124", "Drama"],
    ["tt0000002", "movie", "Le Samouraï", "Le Samouraï", "0", "1967", "\\N", "\\N", "Crime,Drama,Thriller"],
    ["tt0000003", "movie", "Too Few Votes", "Too Few Votes", "0", "2001", "\\N", "90", "Comedy"],
    ["tt0000004", "tvSeries", "A Series", "A Series", "0", "2010", "2015", "50", "Drama"],
    ["tt0000005", "movie", "Adult Title", "Adult Title", "1", "2005", "\\N", "80", "\\N"],
    ["tt0000006", "movie", "No Year", "No Year", "0", "\\N", "\\N", "95", "Drama"],
  ],
  "title.crew": [
    ["tconst", "directors", "writers"],
    ["tt0000001", "nm0000001", "nm0000001,nm0000002"],
    ["tt0000002", "nm0000003", "\\N"],
    ["tt0000003", "nm0000009", "\\N"],
  ],
  "title.principals": [
    ["tconst", "ordering", "nconst", "category", "job", "characters"],
    ["tt0000001", "1", "nm0000010", "actor", "\\N", '["Hirayama"]'],
    ["tt0000001", "2", "nm0000001", "director", "\\N", "\\N"],
    ["tt0000001", "3", "nm0000011", "actress", "\\N", "\\N"],
    ["tt0000001", "4", "nm0000012", "actor", "\\N", "\\N"],
    ["tt0000001", "5", "nm0000013", "actor", "\\N", "\\N"],
    ["tt0000001", "6", "nm0000014", "actor", "\\N", "\\N"],
    ["tt0000001", "7", "nm0000015", "actor", "\\N", "\\N"],
    ["tt0000001", "8", "nm0000016", "actor", "\\N", "\\N"],
    ["tt0000001", "9", "nm0000017", "actress", "\\N", "\\N"],
    ["tt0000003", "1", "nm0000018", "actor", "\\N", "\\N"],
  ],
  "name.basics": [
    ["nconst", "primaryName", "birthYear", "deathYear", "primaryProfession", "knownForTitles"],
    ["nm0000001", "Wim Wenders", "1945", "\\N", "director", "tt0000001"],
    ["nm0000002", "Takuma Takasaki", "\\N", "\\N", "writer", "tt0000001"],
    ["nm0000003", "Jean-Pierre Melville", "1917", "1973", "director", "tt0000002"],
    ["nm0000009", "Unused Director", "\\N", "\\N", "director", "tt0000003"],
    ["nm0000010", "Koji Yakusho", "\\N", "\\N", "actor", "tt0000001"],
    ["nm0000011", "Actress Two", "\\N", "\\N", "actress", "tt0000001"],
    ["nm0000012", "Actor Three", "\\N", "\\N", "actor", "tt0000001"],
    ["nm0000013", "Actor Four", "\\N", "\\N", "actor", "tt0000001"],
    ["nm0000014", "Actor Five", "\\N", "\\N", "actor", "tt0000001"],
    ["nm0000015", "Actor Six", "\\N", "\\N", "actor", "tt0000001"],
    ["nm0000016", "Actor Seven", "\\N", "\\N", "actor", "tt0000001"],
  ],
};

function fixtureSource(dir: string, datasets = DATASETS): { source: DatasetSource; requested: string[] } {
  const requested: string[] = [];
  for (const [name, rows] of Object.entries(datasets)) {
    writeFileSync(join(dir, `${name}.tsv.gz`), Bun.gzipSync(new TextEncoder().encode(tsv(rows))));
  }
  return {
    requested,
    source: async (name) => {
      requested.push(name);
      return Bun.file(join(dir, `${name}.tsv.gz`)).stream();
    },
  };
}

function gzipStream(text: string): ReadableStream<Uint8Array> {
  return new Blob([Bun.gzipSync(new TextEncoder().encode(text))]).stream();
}

describe("tsv parsing", () => {
  it("treats \\N and empty values as null", () => {
    expect(parseTsvValue("\\N")).toBeNull();
    expect(parseTsvValue("")).toBeNull();
    expect(parseTsvValue("Drama")).toBe("Drama");
  });

  it("streams gzipped rows split on tabs, across chunk boundaries", async () => {
    const lines = Array.from(
      { length: 5000 },
      (_, index) => `tt${String(index).padStart(7, "0")}\tTitle "${index}"\t\\N`,
    );
    const rows: string[][] = [];
    for await (const row of tsvRows(gzipStream(`${lines.join("\r\n")}\r\n`))) rows.push(row);
    expect(rows).toHaveLength(5000);
    expect(rows[0]).toEqual(["tt0000000", 'Title "0"', "\\N"]);
    expect(rows[4999]).toEqual(["tt0004999", 'Title "4999"', "\\N"]);
  });

  it("yields a last line without a trailing newline", async () => {
    const rows: string[][] = [];
    for await (const row of tsvRows(gzipStream("a\tb\nc\td"))) rows.push(row);
    expect(rows).toEqual([
      ["a", "b"],
      ["c", "d"],
    ]);
  });
});

describe("MoviesImporter", () => {
  it("imports filtered movies, crew, top-billed cast and referenced people", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    const { source, requested } = fixtureSource(dir);
    const logs: string[] = [];
    const importer = new MoviesImporter(new CatalogConnection(target, 0));
    const result = await importer.run({
      source,
      targetPath: target,
      minVotes: 500,
      minMovies: 1,
      log: (line) => logs.push(line),
    });

    expect(requested).toEqual(["title.ratings", "title.basics", "title.crew", "title.principals", "name.basics"]);
    expect(result).toMatchObject({ movies: 2, genres: 3, media: 0 });
    expect(logs.some((line) => line.startsWith("title.basics:"))).toBe(true);
    expect(existsSync(`${target}.tmp`)).toBe(false);

    const db = new Database(target, { readonly: true });
    try {
      expect(
        db.query("SELECT tconst, title, year, runtime, imdb_rating, imdb_votes FROM movies ORDER BY tconst").all(),
      ).toEqual([
        { tconst: "tt0000001", title: "Perfect Days", year: 2023, runtime: 124, imdb_rating: 8.1, imdb_votes: 12000 },
        { tconst: "tt0000002", title: "Le Samouraï", year: 1967, runtime: null, imdb_rating: 7, imdb_votes: 900 },
      ]);
      expect(db.query("SELECT genre FROM movie_genres WHERE tconst = 'tt0000002' ORDER BY genre").values()).toEqual([
        ["Crime"],
        ["Drama"],
        ["Thriller"],
      ]);
      const cast = db
        .query(
          "SELECT nconst, ordering FROM movie_people WHERE tconst = 'tt0000001' AND role = 'actor' ORDER BY ordering",
        )
        .values();
      expect(cast).toEqual([
        ["nm0000010", 1],
        ["nm0000011", 2],
        ["nm0000012", 3],
        ["nm0000013", 4],
        ["nm0000014", 5],
        ["nm0000015", 6],
      ]);
      expect(
        db
          .query("SELECT nconst, role FROM movie_people WHERE role != 'actor' ORDER BY tconst, role, ordering")
          .values(),
      ).toEqual([
        ["nm0000001", "director"],
        ["nm0000001", "writer"],
        ["nm0000002", "writer"],
        ["nm0000003", "director"],
      ]);
      const people = db.query("SELECT nconst FROM people ORDER BY nconst").values().flat();
      expect(people).not.toContain("nm0000009");
      expect(people).not.toContain("nm0000016");
      expect(people).toContain("nm0000015");
      const meta = Object.fromEntries(db.query("SELECT key, value FROM meta").values());
      expect(meta).toMatchObject({ schema_version: "1", movies: "2", min_votes: "500" });
      expect(meta.imported_at).toBeString();
      const hits = db
        .query(
          "SELECT r.tconst FROM movies_fts JOIN movies_fts_rows r ON r.id = movies_fts.rowid WHERE movies_fts MATCH ?",
        )
        .values('"samourai"*');
      expect(hits).toEqual([["tt0000002"]]);
    } finally {
      db.close();
    }
  });

  it("carries movie_media over from the old catalogue and indexes its English title", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    createTestCatalog(
      [
        {
          tconst: "tt0000002",
          title: "Le Samouraï",
          year: 1967,
          media: { titleEn: "The Samurai", backdropPath: "/s.jpg" },
        },
        { tconst: "tt0009999", title: "Dropped", year: 1990, media: { titleEn: "Gone" } },
      ],
      { path: target },
    );
    const connection = new CatalogConnection(target, 0);
    expect(connection.get()).not.toBeNull();
    const { source } = fixtureSource(dir);
    const result = await new MoviesImporter(connection).run({ source, minMovies: 1 });
    expect(result.media).toBe(1);
    expect(connection.summaries(["tt0000002"]).get("tt0000002")).toMatchObject({
      title: "The Samurai",
      backdropPath: "/s.jpg",
    });
    const sqlite = connection.sqlite();
    const hit = sqlite
      ?.query(
        "SELECT r.tconst FROM movies_fts JOIN movies_fts_rows r ON r.id = movies_fts.rowid WHERE movies_fts MATCH ?",
      )
      .values('"samurai"*');
    expect(hit).toEqual([["tt0000002"]]);
    expect(sqlite?.query("SELECT count(*) FROM movie_media WHERE tconst = 'tt0009999'").values()).toEqual([[0]]);
    connection.close();
  });

  it("writes a fresh import id that another process's connection picks up", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    const { source } = fixtureSource(dir);
    const importer = new MoviesImporter(new CatalogConnection(target, 0));
    await importer.run({ source, targetPath: target, minMovies: 1 });
    const server = new CatalogConnection(target, 0);
    const first = server.sqlite();
    const firstId = first?.query<{ value: string }, []>("SELECT value FROM meta WHERE key = 'import_id'").get()?.value;
    expect(firstId).toBeString();
    await importer.run({ source, targetPath: target, minMovies: 1 });
    const second = server.sqlite();
    expect(second).not.toBe(first);
    const secondId = second
      ?.query<{ value: string }, []>("SELECT value FROM meta WHERE key = 'import_id'")
      .get()?.value;
    expect(secondId).not.toBe(firstId);
    server.close();
    importer.connection.close();
  });

  it("keeps the old catalogue when too few movies are imported", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    createTestCatalog([{ tconst: "tt0000100", title: "Old", year: 2000 }], { path: target });
    const { source } = fixtureSource(dir);
    const importer = new MoviesImporter(new CatalogConnection(target, 0));
    const failure = importer.run({ source, targetPath: target, minMovies: 1000 });
    await expect(failure).rejects.toBeInstanceOf(MoviesImportError);
    await expect(failure).rejects.toMatchObject({
      key: "movies.importTooSmall",
      details: { movies: 2, minMovies: 1000 },
    });
    expect(existsSync(`${target}.tmp`)).toBe(false);
    const db = new Database(target, { readonly: true });
    expect(db.query("SELECT tconst FROM movies").values()).toEqual([["tt0000100"]]);
    db.close();
  });

  it("downloads through the injected fetch from the base URL", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    fixtureSource(dir);
    const urls: string[] = [];
    const fetcher = async (url: string) => {
      urls.push(url);
      const name = url.slice(url.lastIndexOf("/") + 1);
      return new Response(Bun.file(join(dir, name)).stream());
    };
    const result = await new MoviesImporter(new CatalogConnection(target, 0)).run({
      fetch: fetcher,
      baseUrl: "https://example.test/data/",
      targetPath: target,
      minMovies: 1,
    });
    expect(result.movies).toBe(2);
    expect(urls[0]).toBe("https://example.test/data/title.ratings.tsv.gz");
  });

  it("fails cleanly on a failed download", async () => {
    const dir = tempDir();
    const target = join(dir, "catalog.db");
    const fetcher = async () => new Response("nope", { status: 503 });
    const importer = new MoviesImporter(new CatalogConnection(target, 0));
    await expect(importer.run({ fetch: fetcher, targetPath: target })).rejects.toMatchObject({
      status: 502,
      key: "movies.importDownloadFailed",
      details: { dataset: "title.ratings", status: 503 },
    });
    expect(existsSync(target)).toBe(false);
    expect(existsSync(`${target}.tmp`)).toBe(false);
  });
});
