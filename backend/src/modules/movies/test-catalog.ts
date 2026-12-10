import { Database } from "bun:sqlite";
import { renameSync, rmSync } from "fs";
import { MOVIES_CATALOG_PATH } from "../../db/paths";
import type { MediaStatus } from "./catalog-schema";
import { createCatalogSchema } from "./catalog-schema";

export type TestPerson = string | { nconst: string; name: string };

export interface TestCatalogMedia {
  tmdbId?: number | null;
  titleEn?: string | null;
  overview?: string | null;
  language?: string | null;
  backdropPath?: string | null;
  posterPath?: string | null;
  status?: MediaStatus;
  checkedAt?: number;
}

export interface TestCatalogMovie {
  tconst: string;
  title: string;
  originalTitle?: string;
  year: number;
  runtime?: number | null;
  imdbRating?: number | null;
  imdbVotes?: number;
  genres?: string[];
  directors?: TestPerson[];
  writers?: TestPerson[];
  cast?: TestPerson[];
  media?: TestCatalogMedia | null;
}

export interface TestCatalogOptions {
  path?: string;
  importedAt?: string;
}

class PersonIds {
  private readonly byName = new Map<string, string>();

  resolve(person: TestPerson): { nconst: string; name: string } {
    if (typeof person !== "string") return person;
    let nconst = this.byName.get(person);
    if (!nconst) {
      nconst = `nm${String(this.byName.size + 1).padStart(7, "0")}`;
      this.byName.set(person, nconst);
    }
    return { nconst, name: person };
  }
}

function insertMovie(sqlite: Database, movie: TestCatalogMovie, people: PersonIds, rowId: number): void {
  sqlite.run(
    "INSERT INTO movies (tconst, title, original_title, year, runtime, imdb_rating, imdb_votes) VALUES (?, ?, ?, ?, ?, ?, ?)",
    [
      movie.tconst,
      movie.title,
      movie.originalTitle ?? movie.title,
      movie.year,
      movie.runtime ?? null,
      movie.imdbRating ?? null,
      movie.imdbVotes ?? 10_000,
    ],
  );
  for (const genre of movie.genres ?? []) {
    sqlite.run("INSERT INTO movie_genres (tconst, genre) VALUES (?, ?)", [movie.tconst, genre]);
  }
  const credits = [
    ["director", movie.directors],
    ["writer", movie.writers],
    ["actor", movie.cast],
  ] as const;
  for (const [role, list] of credits) {
    (list ?? []).forEach((entry, index) => {
      const person = people.resolve(entry);
      sqlite.run("INSERT OR IGNORE INTO people (nconst, name) VALUES (?, ?)", [person.nconst, person.name]);
      sqlite.run("INSERT INTO movie_people (tconst, nconst, role, ordering) VALUES (?, ?, ?, ?)", [
        movie.tconst,
        person.nconst,
        role,
        index + 1,
      ]);
    });
  }
  const media = movie.media;
  if (media) {
    sqlite.run(
      "INSERT INTO movie_media (tconst, tmdb_id, title_en, overview, language, backdrop_path, poster_path, status, checked_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
      [
        movie.tconst,
        media.tmdbId ?? null,
        media.titleEn ?? null,
        media.overview ?? null,
        media.language ?? null,
        media.backdropPath ?? null,
        media.posterPath ?? null,
        media.status ?? "found",
        media.checkedAt ?? Date.now(),
      ],
    );
  }
  sqlite.run("INSERT INTO movies_fts_rows (id, tconst) VALUES (?, ?)", [rowId, movie.tconst]);
  sqlite.run("INSERT INTO movies_fts (rowid, title, original_title, title_en) VALUES (?, ?, ?, ?)", [
    rowId,
    movie.title,
    movie.originalTitle ?? movie.title,
    media?.titleEn ?? null,
  ]);
}

export function createTestCatalog(movies: TestCatalogMovie[], options: TestCatalogOptions = {}): string {
  const path = options.path ?? MOVIES_CATALOG_PATH;
  const tmpPath = `${path}.tmp`;
  rmSync(tmpPath, { force: true });
  const sqlite = new Database(tmpPath);
  try {
    createCatalogSchema(sqlite);
    const people = new PersonIds();
    sqlite.transaction(() => {
      movies.forEach((movie, index) => {
        insertMovie(sqlite, movie, people, index + 1);
      });
      sqlite.run("INSERT OR REPLACE INTO meta (key, value) VALUES ('imported_at', ?)", [
        options.importedAt ?? new Date().toISOString(),
      ]);
      sqlite.run("INSERT OR REPLACE INTO meta (key, value) VALUES ('movies', ?)", [String(movies.length)]);
      sqlite.run("INSERT OR REPLACE INTO meta (key, value) VALUES ('import_id', ?)", [crypto.randomUUID()]);
    })();
  } finally {
    sqlite.close();
  }
  renameSync(tmpPath, path);
  return path;
}

export function removeTestCatalog(path: string = MOVIES_CATALOG_PATH): void {
  rmSync(path, { force: true });
}
