import { afterEach, describe, expect, it } from "bun:test";
import { Database } from "bun:sqlite";
import { mkdtempSync, rmSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { AppError } from "../../utils/errors";
import { CatalogConnection } from "./catalog-db";
import { createTestCatalog } from "./test-catalog";

const dirs: string[] = [];

function tempPath(): string {
  const dir = mkdtempSync(join(tmpdir(), "movies-catalog-"));
  dirs.push(dir);
  return join(dir, "movies-catalog.db");
}

afterEach(() => {
  for (const dir of dirs.splice(0)) rmSync(dir, { recursive: true, force: true });
});

describe("CatalogConnection", () => {
  it("returns null and throws catalogMissing while the file is missing", () => {
    const connection = new CatalogConnection(tempPath(), 0);
    expect(connection.get()).toBeNull();
    expect(connection.info()).toBeNull();
    expect(connection.summaries(["tt0111161"]).size).toBe(0);
    try {
      connection.require();
      throw new Error("expected require to throw");
    } catch (error) {
      expect(error).toBeInstanceOf(AppError);
      expect((error as AppError).status).toBe(503);
      expect((error as AppError).key).toBe("movies.catalogMissing");
    }
  });

  it("builds summaries with genres, directors and media", () => {
    const path = tempPath();
    createTestCatalog(
      [
        {
          tconst: "tt0111161",
          title: "De Ontsnapping",
          originalTitle: "The Shawshank Redemption",
          year: 1994,
          runtime: 142,
          imdbRating: 9.3,
          imdbVotes: 3_000_000,
          genres: ["Drama", "Crime"],
          directors: ["Frank Darabont"],
          writers: ["Stephen King", "Frank Darabont"],
          cast: ["Tim Robbins", "Morgan Freeman"],
          media: { titleEn: "The Shawshank Redemption", backdropPath: "/b.jpg", posterPath: "/p.jpg" },
        },
        { tconst: "tt0068646", title: "The Godfather", year: 1972 },
      ],
      { path },
    );
    const connection = new CatalogConnection(path, 0);
    const summaries = connection.summaries(["tt0111161", "tt0068646", "tt9999999"]);
    expect(summaries.size).toBe(2);
    expect(summaries.get("tt0111161")).toEqual({
      tconst: "tt0111161",
      title: "The Shawshank Redemption",
      originalTitle: "The Shawshank Redemption",
      year: 1994,
      runtime: 142,
      genres: ["Crime", "Drama"],
      directors: ["Frank Darabont"],
      imdbRating: 9.3,
      imdbVotes: 3_000_000,
      backdropPath: "/b.jpg",
      posterPath: "/p.jpg",
    });
    expect(summaries.get("tt0068646")).toMatchObject({ title: "The Godfather", directors: [], backdropPath: null });
    connection.close();
  });

  it("indexes titles for prefix search without diacritics", () => {
    const path = tempPath();
    createTestCatalog(
      [{ tconst: "tt0211915", title: "Amélie", originalTitle: "Le fabuleux destin d'Amélie Poulain", year: 2001 }],
      {
        path,
      },
    );
    const sqlite = new Database(path, { readonly: true });
    const row = sqlite
      .query<{ tconst: string }, [string]>(
        "SELECT r.tconst FROM movies_fts f JOIN movies_fts_rows r ON r.id = f.rowid WHERE movies_fts MATCH ? ORDER BY bm25(movies_fts)",
      )
      .get('"amel"*');
    sqlite.close();
    expect(row?.tconst).toBe("tt0211915");
  });

  it("reopens when the file is replaced", () => {
    const path = tempPath();
    createTestCatalog([{ tconst: "tt0111161", title: "One", year: 1994 }], { path });
    const connection = new CatalogConnection(path, 0);
    expect(connection.info()?.movies).toBe(1);
    createTestCatalog(
      [
        { tconst: "tt0111161", title: "One", year: 1994 },
        { tconst: "tt0068646", title: "Two", year: 1972 },
      ],
      { path },
    );
    expect(connection.info()?.movies).toBe(2);
    rmSync(path);
    expect(connection.get()).toBeNull();
  });

  it("keeps the connection open across media writes", () => {
    const path = tempPath();
    createTestCatalog([{ tconst: "tt0111161", title: "One", year: 1994 }], { path });
    const connection = new CatalogConnection(path, 0);
    const opened = connection.sqlite();
    expect(opened).not.toBeNull();
    const writer = new Database(path);
    writer.run(
      "INSERT OR REPLACE INTO movie_media (tconst, status, checked_at, poster_path) VALUES ('tt0111161', 'found', ?, '/p.jpg')",
      [Date.now()],
    );
    writer.close();
    expect(connection.sqlite()).toBe(opened);
    expect(connection.summaries(["tt0111161"]).get("tt0111161")?.posterPath).toBe("/p.jpg");
    connection.close();
  });

  it("reopens when the import id changes", () => {
    const path = tempPath();
    createTestCatalog([{ tconst: "tt0111161", title: "One", year: 1994 }], { path });
    const connection = new CatalogConnection(path, 0);
    const opened = connection.sqlite();
    const writer = new Database(path);
    writer.run("UPDATE meta SET value = 'next' WHERE key = 'import_id'");
    writer.close();
    expect(connection.sqlite()).not.toBe(opened);
    connection.close();
  });

  it("waits for the recheck interval before reopening", () => {
    const path = tempPath();
    const connection = new CatalogConnection(path, 60_000);
    expect(connection.get()).toBeNull();
    createTestCatalog([{ tconst: "tt0111161", title: "One", year: 1994 }], { path });
    expect(connection.get()).toBeNull();
    connection.reload();
    expect(connection.info()?.movies).toBe(1);
    connection.close();
  });
});
