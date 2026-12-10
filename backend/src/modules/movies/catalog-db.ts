import { Database } from "bun:sqlite";
import { existsSync, statSync } from "fs";
import { and, asc, count, eq, inArray } from "drizzle-orm";
import { type BunSQLiteDatabase, drizzle } from "drizzle-orm/bun-sqlite";
import { MOVIES_CATALOG_PATH } from "../../db/paths";
import { AppError } from "../../utils/errors";
import type { MovieCatalogInfo, MovieSummary } from "../../types/movies";
import {
  CATALOG_SCHEMA_VERSION,
  catalogGenres,
  catalogMedia,
  catalogMeta,
  catalogMoviePeople,
  catalogMovies,
  catalogPeople,
  catalogSchema,
} from "./catalog-schema";

export type CatalogDb = BunSQLiteDatabase<typeof catalogSchema>;

interface OpenCatalog {
  sqlite: Database;
  db: CatalogDb;
  inode: number;
  importId: string | null;
}

export const CATALOG_RECHECK_MS = process.env.NODE_ENV === "test" ? 0 : 30_000;

function fileInode(path: string): number | null {
  if (!existsSync(path)) return null;
  return statSync(path).ino;
}

function readMeta(sqlite: Database, key: string): string | null {
  try {
    return sqlite.query<{ value: string }, [string]>("SELECT value FROM meta WHERE key = ?").get(key)?.value ?? null;
  } catch {
    return null;
  }
}

function readSchemaVersion(sqlite: Database): number | null {
  const value = readMeta(sqlite, "schema_version");
  return value === null ? null : Number(value);
}

function groupPairs(pairs: [string, string][]): Map<string, string[]> {
  const map = new Map<string, string[]>();
  for (const [key, value] of pairs) {
    const list = map.get(key);
    if (list) list.push(value);
    else map.set(key, [value]);
  }
  return map;
}

export class CatalogConnection {
  private current: OpenCatalog | null = null;
  private checkedAt = Number.NEGATIVE_INFINITY;

  constructor(
    readonly path: string = MOVIES_CATALOG_PATH,
    private readonly recheckMs: number = CATALOG_RECHECK_MS,
  ) {}

  get(): CatalogDb | null {
    const now = Date.now();
    if (now - this.checkedAt >= this.recheckMs) {
      this.checkedAt = now;
      this.refresh();
    }
    return this.current?.db ?? null;
  }

  require(): CatalogDb {
    const db = this.get();
    if (!db) throw new AppError(503, "movies.catalogMissing");
    return db;
  }

  sqlite(): Database | null {
    this.get();
    return this.current?.sqlite ?? null;
  }

  reload(): void {
    this.checkedAt = Date.now();
    this.close();
    this.refresh();
  }

  close(): void {
    this.current?.sqlite.close();
    this.current = null;
  }

  info(): MovieCatalogInfo | null {
    const db = this.get();
    if (!db) return null;
    const meta = new Map(
      db
        .select()
        .from(catalogMeta)
        .all()
        .map((row) => [row.key, row.value]),
    );
    const counted = Number(meta.get("movies"));
    const movies =
      Number.isFinite(counted) && meta.has("movies")
        ? counted
        : (db.select({ total: count() }).from(catalogMovies).get()?.total ?? 0);
    return {
      importedAt: meta.get("imported_at") ?? null,
      movies,
      schemaVersion: Number(meta.get("schema_version") ?? CATALOG_SCHEMA_VERSION),
    };
  }

  summaries(tconsts: string[]): Map<string, MovieSummary> {
    const result = new Map<string, MovieSummary>();
    const db = this.get();
    const unique = [...new Set(tconsts)];
    if (!db || unique.length === 0) return result;
    for (let start = 0; start < unique.length; start += 500) {
      const chunk = unique.slice(start, start + 500);
      const rows = db
        .select({ movie: catalogMovies, media: catalogMedia })
        .from(catalogMovies)
        .leftJoin(catalogMedia, eq(catalogMedia.tconst, catalogMovies.tconst))
        .where(inArray(catalogMovies.tconst, chunk))
        .all();
      const genres = groupPairs(
        db
          .select()
          .from(catalogGenres)
          .where(inArray(catalogGenres.tconst, chunk))
          .orderBy(asc(catalogGenres.genre))
          .all()
          .map((row): [string, string] => [row.tconst, row.genre]),
      );
      const directors = groupPairs(
        db
          .select({ tconst: catalogMoviePeople.tconst, name: catalogPeople.name })
          .from(catalogMoviePeople)
          .innerJoin(catalogPeople, eq(catalogPeople.nconst, catalogMoviePeople.nconst))
          .where(and(inArray(catalogMoviePeople.tconst, chunk), eq(catalogMoviePeople.role, "director")))
          .orderBy(asc(catalogMoviePeople.ordering))
          .all()
          .map((row): [string, string] => [row.tconst, row.name]),
      );
      for (const { movie, media } of rows) {
        result.set(movie.tconst, {
          tconst: movie.tconst,
          title: media?.titleEn || movie.title,
          originalTitle: movie.originalTitle,
          year: movie.year,
          runtime: movie.runtime,
          genres: genres.get(movie.tconst) ?? [],
          directors: directors.get(movie.tconst) ?? [],
          imdbRating: movie.imdbRating,
          imdbVotes: movie.imdbVotes,
          backdropPath: media?.backdropPath ?? null,
          posterPath: media?.posterPath ?? null,
        });
      }
    }
    return result;
  }

  private refresh(): void {
    const inode = fileInode(this.path);
    const current = this.current;
    if (current && inode === current.inode && readMeta(current.sqlite, "import_id") === current.importId) return;
    this.close();
    if (inode === null) return;
    const sqlite = new Database(this.path);
    sqlite.run("PRAGMA busy_timeout = 5000");
    if (readSchemaVersion(sqlite) !== CATALOG_SCHEMA_VERSION) {
      sqlite.close();
      return;
    }
    const importId = readMeta(sqlite, "import_id");
    this.current = { sqlite, db: drizzle(sqlite, { schema: catalogSchema }), inode, importId };
  }
}
