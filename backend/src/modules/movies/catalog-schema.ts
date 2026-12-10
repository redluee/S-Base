import type { Database } from "bun:sqlite";
import { check, index, integer, primaryKey, real, sqliteTable, text } from "drizzle-orm/sqlite-core";
import { sql } from "drizzle-orm";
import { MOVIE_PERSON_ROLES } from "../../shared/movies";

export const CATALOG_SCHEMA_VERSION = 1;
export const MEDIA_STATUSES = ["found", "missing", "error"] as const;
export type MediaStatus = (typeof MEDIA_STATUSES)[number];

export const catalogMovies = sqliteTable("movies", {
  tconst: text("tconst").primaryKey(),
  title: text("title").notNull(),
  originalTitle: text("original_title").notNull(),
  year: integer("year").notNull(),
  runtime: integer("runtime"),
  imdbRating: real("imdb_rating"),
  imdbVotes: integer("imdb_votes").notNull(),
});

export const catalogGenres = sqliteTable(
  "movie_genres",
  {
    tconst: text("tconst").notNull(),
    genre: text("genre").notNull(),
  },
  (table) => [primaryKey({ columns: [table.tconst, table.genre] }), index("movie_genres_genre").on(table.genre)],
);

export const catalogPeople = sqliteTable("people", {
  nconst: text("nconst").primaryKey(),
  name: text("name").notNull(),
});

export const catalogMoviePeople = sqliteTable(
  "movie_people",
  {
    tconst: text("tconst").notNull(),
    nconst: text("nconst").notNull(),
    role: text("role", { enum: MOVIE_PERSON_ROLES }).notNull(),
    ordering: integer("ordering").notNull(),
  },
  (table) => [
    primaryKey({ columns: [table.tconst, table.nconst, table.role] }),
    index("movie_people_nconst").on(table.nconst),
    index("movie_people_tconst").on(table.tconst),
    check("movie_people_role", sql`${table.role} IN ('director', 'writer', 'actor')`),
  ],
);

export const catalogFtsRows = sqliteTable("movies_fts_rows", {
  id: integer("id").primaryKey(),
  tconst: text("tconst").notNull().unique(),
});

export const catalogMedia = sqliteTable(
  "movie_media",
  {
    tconst: text("tconst").primaryKey(),
    tmdbId: integer("tmdb_id"),
    titleEn: text("title_en"),
    overview: text("overview"),
    language: text("language"),
    backdropPath: text("backdrop_path"),
    posterPath: text("poster_path"),
    status: text("status", { enum: MEDIA_STATUSES }).notNull(),
    checkedAt: integer("checked_at").notNull(),
  },
  (table) => [check("movie_media_status", sql`${table.status} IN ('found', 'missing', 'error')`)],
);

export const catalogMeta = sqliteTable("meta", {
  key: text("key").primaryKey(),
  value: text("value").notNull(),
});

export const catalogSchema = {
  catalogMovies,
  catalogGenres,
  catalogPeople,
  catalogMoviePeople,
  catalogFtsRows,
  catalogMedia,
  catalogMeta,
};

export type CatalogMediaRow = typeof catalogMedia.$inferSelect;

const CATALOG_DDL = `
CREATE TABLE IF NOT EXISTS movies (
  tconst TEXT PRIMARY KEY NOT NULL,
  title TEXT NOT NULL,
  original_title TEXT NOT NULL,
  year INTEGER NOT NULL,
  runtime INTEGER,
  imdb_rating REAL,
  imdb_votes INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS movie_genres (
  tconst TEXT NOT NULL,
  genre TEXT NOT NULL,
  PRIMARY KEY (tconst, genre)
);
CREATE INDEX IF NOT EXISTS movie_genres_genre ON movie_genres(genre);
CREATE TABLE IF NOT EXISTS people (
  nconst TEXT PRIMARY KEY NOT NULL,
  name TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS movie_people (
  tconst TEXT NOT NULL,
  nconst TEXT NOT NULL,
  role TEXT NOT NULL CHECK (role IN ('director', 'writer', 'actor')),
  ordering INTEGER NOT NULL,
  PRIMARY KEY (tconst, nconst, role)
);
CREATE INDEX IF NOT EXISTS movie_people_nconst ON movie_people(nconst);
CREATE INDEX IF NOT EXISTS movie_people_tconst ON movie_people(tconst);
CREATE TABLE IF NOT EXISTS movies_fts_rows (
  id INTEGER PRIMARY KEY NOT NULL,
  tconst TEXT NOT NULL UNIQUE
);
CREATE VIRTUAL TABLE IF NOT EXISTS movies_fts USING fts5(
  title, original_title, title_en, content='', tokenize="unicode61 remove_diacritics 2"
);
CREATE TABLE IF NOT EXISTS movie_media (
  tconst TEXT PRIMARY KEY NOT NULL,
  tmdb_id INTEGER,
  title_en TEXT,
  overview TEXT,
  language TEXT,
  backdrop_path TEXT,
  poster_path TEXT,
  status TEXT NOT NULL CHECK (status IN ('found', 'missing', 'error')),
  checked_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS meta (
  key TEXT PRIMARY KEY NOT NULL,
  value TEXT NOT NULL
);
`;

export function createCatalogSchema(db: Database): void {
  db.exec(CATALOG_DDL);
  db.run("INSERT OR REPLACE INTO meta (key, value) VALUES ('schema_version', ?)", [String(CATALOG_SCHEMA_VERSION)]);
}
