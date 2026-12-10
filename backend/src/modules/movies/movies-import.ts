import { Database } from "bun:sqlite";
import { existsSync, renameSync, rmSync } from "fs";
import { CATALOG_MIN_VOTES } from "../../shared/movies";
import type { CatalogConnection } from "./catalog-db";
import { FILL_FTS_SQL } from "./catalog-fts";
import { CATALOG_SCHEMA_VERSION, createCatalogSchema } from "./catalog-schema";
import {
  type DatasetSource,
  type FetchLike,
  fetchDatasetSource,
  firstField,
  type ImdbDataset,
  MoviesImportError,
  parseTsvInt,
  parseTsvList,
  parseTsvValue,
  readDataset,
} from "./movies-import-tsv";

export type { DatasetSource, FetchLike, ImdbDataset } from "./movies-import-tsv";
export { MoviesImportError } from "./movies-import-tsv";
export { parseTsvValue, tsvRows } from "./movies-import-tsv";

export const IMDB_DATASETS_BASE = "https://datasets.imdbws.com";
export const CATALOG_MIN_MOVIES = 1000;
export const CAST_LIMIT = 6;

export interface MoviesImportOptions {
  baseUrl?: string;
  fetch?: FetchLike;
  source?: DatasetSource;
  targetPath?: string;
  minVotes?: number;
  minMovies?: number;
  log?: (line: string) => void;
}

export interface MoviesImportResult {
  movies: number;
  people: number;
  genres: number;
  credits: number;
  media: number;
  durationMs: number;
}

interface Rating {
  rating: number | null;
  votes: number;
}

const CARRY_MEDIA_SQL = `INSERT OR REPLACE INTO movie_media
  (tconst, tmdb_id, title_en, overview, language, backdrop_path, poster_path, status, checked_at)
  SELECT o.tconst, o.tmdb_id, o.title_en, o.overview, o.language, o.backdrop_path, o.poster_path, o.status, o.checked_at
  FROM old.movie_media o WHERE o.tconst IN (SELECT tconst FROM movies)`;

const CAST_FROM_PRINCIPALS_SQL = `INSERT OR IGNORE INTO movie_people (tconst, nconst, role, ordering)
  SELECT tconst, nconst, 'actor', billed FROM (
    SELECT tconst, nconst, row_number() OVER (PARTITION BY tconst ORDER BY first, nconst) AS billed
    FROM (SELECT tconst, nconst, min(ordering) AS first FROM principals GROUP BY tconst, nconst)
  ) WHERE billed <= ?`;

function imdbNumber(id: string): number {
  return Number(id.slice(2));
}

function countRows(sqlite: Database, sql: string): number {
  return sqlite.query<{ total: number }, []>(sql).get()?.total ?? 0;
}

class CatalogBuilder {
  readonly ratings = new Map<number, Rating>();
  readonly kept = new Set<number>();

  constructor(
    readonly sqlite: Database,
    readonly source: DatasetSource,
    readonly minVotes: number,
    readonly log: (line: string) => void,
  ) {}

  private async read(
    name: ImdbDataset,
    required: string[],
    onRow: (fields: string[], columns: number[]) => void,
    keepLine?: (line: string) => boolean,
  ): Promise<void> {
    const started = Date.now();
    this.log(`${name}: downloading`);
    const stream = await this.source(name);
    this.sqlite.run("BEGIN");
    try {
      const lines = await readDataset(stream, {
        required,
        onRow,
        keepLine,
        onProgress: (count) => this.log(`${name}: ${count.toLocaleString("en-US")} rows`),
      });
      this.sqlite.run("COMMIT");
      this.log(`${name}: ${lines.toLocaleString("en-US")} rows in ${((Date.now() - started) / 1000).toFixed(1)} s`);
    } catch (error) {
      this.sqlite.run("ROLLBACK");
      throw error;
    }
  }

  async ratingsPass(): Promise<void> {
    await this.read("title.ratings", ["tconst", "averageRating", "numVotes"], (fields, [id, rating, votes]) => {
      const numVotes = parseTsvInt(fields[votes]) ?? 0;
      if (numVotes < this.minVotes) return;
      const average = parseTsvValue(fields[rating]);
      this.ratings.set(imdbNumber(fields[id]), { rating: average === null ? null : Number(average), votes: numVotes });
    });
  }

  async basicsPass(): Promise<void> {
    const movie = this.sqlite.prepare(
      "INSERT OR IGNORE INTO movies (tconst, title, original_title, year, runtime, imdb_rating, imdb_votes) VALUES (?, ?, ?, ?, ?, ?, ?)",
    );
    const genre = this.sqlite.prepare("INSERT OR IGNORE INTO movie_genres (tconst, genre) VALUES (?, ?)");
    const columns = ["tconst", "titleType", "primaryTitle", "originalTitle", "isAdult", "startYear"];
    await this.read(
      "title.basics",
      [...columns, "runtimeMinutes", "genres"],
      (fields, [id, type, primary, original, adult, startYear, runtime, genres]) => {
        const tconst = fields[id];
        const rating = this.ratings.get(imdbNumber(tconst));
        const year = parseTsvInt(fields[startYear]);
        if (!rating || fields[type] !== "movie" || fields[adult] !== "0" || year === null) return;
        const title = parseTsvValue(fields[primary]);
        if (!title) return;
        movie.run(
          tconst,
          title,
          parseTsvValue(fields[original]) ?? title,
          year,
          parseTsvInt(fields[runtime]),
          rating.rating,
          rating.votes,
        );
        for (const name of parseTsvList(fields[genres])) genre.run(tconst, name);
        this.kept.add(imdbNumber(tconst));
      },
      (line) => this.ratings.has(imdbNumber(firstField(line))),
    );
    this.ratings.clear();
  }

  async crewPass(): Promise<void> {
    const credit = this.sqlite.prepare(
      "INSERT OR IGNORE INTO movie_people (tconst, nconst, role, ordering) VALUES (?, ?, ?, ?)",
    );
    await this.read(
      "title.crew",
      ["tconst", "directors", "writers"],
      (fields, [id, directors, writers]) => {
        const tconst = fields[id];
        const roles = [
          ["director", parseTsvList(fields[directors])],
          ["writer", parseTsvList(fields[writers])],
        ] as const;
        for (const [role, list] of roles) {
          list.forEach((nconst, index) => {
            credit.run(tconst, nconst, role, index + 1);
          });
        }
      },
      (line) => this.kept.has(imdbNumber(firstField(line))),
    );
  }

  async principalsPass(): Promise<void> {
    this.sqlite.run(
      "CREATE TEMP TABLE principals (tconst TEXT NOT NULL, nconst TEXT NOT NULL, ordering INTEGER NOT NULL)",
    );
    const principal = this.sqlite.prepare("INSERT INTO principals (tconst, nconst, ordering) VALUES (?, ?, ?)");
    await this.read(
      "title.principals",
      ["tconst", "ordering", "nconst", "category"],
      (fields, [id, ordering, nconst, category]) => {
        const kind = fields[category];
        if (kind !== "actor" && kind !== "actress") return;
        principal.run(fields[id], fields[nconst], parseTsvInt(fields[ordering]) ?? 999);
      },
      (line) => this.kept.has(imdbNumber(firstField(line))),
    );
    this.sqlite.run(CAST_FROM_PRINCIPALS_SQL, [CAST_LIMIT]);
    this.sqlite.run("DROP TABLE principals");
  }

  async namesPass(): Promise<void> {
    const people = new Set(
      this.sqlite
        .query<{ nconst: string }, []>("SELECT DISTINCT nconst FROM movie_people")
        .all()
        .map((row) => imdbNumber(row.nconst)),
    );
    const person = this.sqlite.prepare("INSERT OR IGNORE INTO people (nconst, name) VALUES (?, ?)");
    await this.read(
      "name.basics",
      ["nconst", "primaryName"],
      (fields, [id, name]) => {
        const value = parseTsvValue(fields[name]);
        if (value) person.run(fields[id], value);
      },
      (line) => people.has(imdbNumber(firstField(line))),
    );
    this.sqlite.run("DELETE FROM movie_people WHERE nconst NOT IN (SELECT nconst FROM people)");
  }
}

function carryMedia(sqlite: Database, previousPath: string, log: (line: string) => void): void {
  if (!existsSync(previousPath)) return;
  try {
    sqlite.run("ATTACH DATABASE ? AS old", [previousPath]);
    try {
      sqlite.run(CARRY_MEDIA_SQL);
    } finally {
      sqlite.run("DETACH DATABASE old");
    }
  } catch (error) {
    log(`Could not carry media over: ${error instanceof Error ? error.message : String(error)}`);
  }
}

function newImportId(): string {
  return `${Date.now()}-${crypto.randomUUID()}`;
}

function writeMeta(sqlite: Database, minVotes: number, counts: Record<string, number>): void {
  const meta = sqlite.prepare("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)");
  const values: [string, string][] = [
    ["schema_version", String(CATALOG_SCHEMA_VERSION)],
    ["imported_at", new Date().toISOString()],
    ["import_id", newImportId()],
    ["min_votes", String(minVotes)],
    ...Object.entries(counts).map(([key, value]): [string, string] => [key, String(value)]),
  ];
  sqlite.transaction(() => {
    for (const [key, value] of values) meta.run(key, value);
  })();
}

export class MoviesImporter {
  constructor(readonly connection: CatalogConnection) {}

  async run(options: MoviesImportOptions = {}): Promise<MoviesImportResult> {
    const started = Date.now();
    const log = options.log ?? (() => undefined);
    const targetPath = options.targetPath ?? this.connection.path;
    const tmpPath = `${targetPath}.tmp`;
    const minVotes = options.minVotes ?? CATALOG_MIN_VOTES;
    const minMovies = options.minMovies ?? CATALOG_MIN_MOVIES;
    const source = options.source ?? fetchDatasetSource(options.baseUrl ?? IMDB_DATASETS_BASE, options.fetch ?? fetch);
    rmSync(tmpPath, { force: true });
    const sqlite = new Database(tmpPath);
    let result: MoviesImportResult;
    try {
      sqlite.run("PRAGMA journal_mode = OFF");
      sqlite.run("PRAGMA synchronous = OFF");
      createCatalogSchema(sqlite);
      const builder = new CatalogBuilder(sqlite, source, minVotes, log);
      await builder.ratingsPass();
      await builder.basicsPass();
      await builder.crewPass();
      await builder.principalsPass();
      await builder.namesPass();
      const movies = countRows(sqlite, "SELECT count(*) AS total FROM movies");
      if (movies < minMovies) throw new MoviesImportError("movies.importTooSmall", { movies, minMovies });
      sqlite.run("ANALYZE");
      carryMedia(sqlite, targetPath, log);
      sqlite.transaction(() => {
        for (const statement of FILL_FTS_SQL) sqlite.run(statement);
      })();
      const counts = {
        movies,
        people: countRows(sqlite, "SELECT count(*) AS total FROM people"),
        genres: countRows(sqlite, "SELECT count(DISTINCT genre) AS total FROM movie_genres"),
        credits: countRows(sqlite, "SELECT count(*) AS total FROM movie_people"),
        media: countRows(sqlite, "SELECT count(*) AS total FROM movie_media"),
      };
      writeMeta(sqlite, minVotes, counts);
      sqlite.run("PRAGMA journal_mode = DELETE");
      result = { ...counts, durationMs: 0 };
    } catch (error) {
      sqlite.close();
      rmSync(tmpPath, { force: true });
      throw error;
    }
    sqlite.close();
    renameSync(tmpPath, targetPath);
    if (targetPath === this.connection.path) this.connection.reload();
    result.durationMs = Date.now() - started;
    log(`Catalogue written to ${targetPath}`);
    return result;
  }
}
