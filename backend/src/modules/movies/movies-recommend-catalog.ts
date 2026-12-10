import type { Database } from "bun:sqlite";
import { movieDecade, RECOMMEND_MIN_VOTES } from "../../shared/movies";
import { BAYES_PRIOR_VOTES, billingWeight, type MovieFeature, mildIdf, WRITER_MAX_ORDERING } from "./movies-scoring";

export interface FeaturedMovie {
  tconst: string;
  year: number;
  runtime: number | null;
  imdbRating: number | null;
  imdbVotes: number;
  features: MovieFeature[];
  genres: string[];
  directors: string[];
  writers: string[];
}

interface PersonRow {
  tconst: string;
  role: "director" | "writer" | "actor";
  nconst: string;
  ordering: number;
}

const PEOPLE_CANDIDATE_LIMIT = 3000;

function json(values: Iterable<string>): string {
  return JSON.stringify([...values]);
}

export class RecommendCatalog {
  readonly size: number;
  readonly mean: number;
  private readonly genreFrequency = new Map<string, number>();
  private readonly personFrequency = new Map<string, number>();
  private readonly bayesTop = new Map<string, string[]>();

  constructor(readonly sqlite: Database) {
    const totals = sqlite
      .query<{ total: number; mean: number | null }, [number]>(
        "SELECT count(*) AS total, avg(imdb_rating) AS mean FROM movies WHERE imdb_votes >= ?",
      )
      .get(RECOMMEND_MIN_VOTES);
    this.size = totals?.total ?? 0;
    this.mean = totals?.mean ?? 6.5;
    const genres = sqlite
      .query<{ genre: string; df: number }, [number]>(
        "SELECT g.genre AS genre, count(*) AS df FROM movie_genres g JOIN movies m ON m.tconst = g.tconst WHERE m.imdb_votes >= ? GROUP BY g.genre",
      )
      .all(RECOMMEND_MIN_VOTES);
    for (const row of genres) this.genreFrequency.set(row.genre, row.df);
  }

  genreSize(genre: string): number {
    return this.genreFrequency.get(genre) ?? 0;
  }

  personIdf(key: string): number {
    return mildIdf(this.personFrequency.get(key) ?? 0, this.size);
  }

  loadPersonFrequencies(keys: Iterable<string>): void {
    const missing = new Set<string>();
    for (const key of keys) {
      const [type, value] = splitKey(key);
      if (type !== "genre" && type !== "decade" && !this.personFrequency.has(key)) missing.add(value);
    }
    if (missing.size === 0) return;
    const rows = this.sqlite
      .query<{ role: string; nconst: string; df: number }, [string, number]>(
        "SELECT mp.role AS role, mp.nconst AS nconst, count(*) AS df FROM movie_people mp JOIN movies m ON m.tconst = mp.tconst WHERE mp.nconst IN (SELECT value FROM json_each(?)) AND m.imdb_votes >= ? GROUP BY mp.role, mp.nconst",
      )
      .all(json(missing), RECOMMEND_MIN_VOTES);
    for (const nconst of missing) {
      for (const role of ["director", "writer", "actor"]) this.personFrequency.set(`${role}:${nconst}`, 0);
    }
    for (const row of rows) this.personFrequency.set(`${row.role}:${row.nconst}`, row.df);
  }

  featured(tconsts: Iterable<string>): Map<string, FeaturedMovie> {
    const list = json(tconsts);
    const result = new Map<string, FeaturedMovie>();
    const movies = this.sqlite
      .query<
        { tconst: string; year: number; runtime: number | null; imdbRating: number | null; imdbVotes: number },
        [string]
      >(
        "SELECT tconst, year, runtime, imdb_rating AS imdbRating, imdb_votes AS imdbVotes FROM movies WHERE tconst IN (SELECT value FROM json_each(?))",
      )
      .all(list);
    for (const movie of movies) {
      result.set(movie.tconst, {
        ...movie,
        features: [{ key: `decade:${movieDecade(movie.year)}`, type: "decade", billing: 1 }],
        genres: [],
        directors: [],
        writers: [],
      });
    }
    const genres = this.sqlite
      .query<{ tconst: string; genre: string }, [string]>(
        "SELECT tconst, genre FROM movie_genres WHERE tconst IN (SELECT value FROM json_each(?))",
      )
      .all(list);
    for (const row of genres) {
      const movie = result.get(row.tconst);
      if (!movie) continue;
      movie.features.push({ key: `genre:${row.genre}`, type: "genre", billing: 1 });
      movie.genres.push(row.genre);
    }
    const people = this.sqlite
      .query<PersonRow, [string]>(
        "SELECT tconst, role, nconst, ordering FROM movie_people WHERE tconst IN (SELECT value FROM json_each(?))",
      )
      .all(list);
    for (const row of people) {
      const movie = result.get(row.tconst);
      if (!movie) continue;
      if (row.role === "director") movie.directors.push(row.nconst);
      if (row.role === "writer") movie.writers.push(row.nconst);
      if (row.role === "writer" && row.ordering > WRITER_MAX_ORDERING) continue;
      const billing = row.role === "actor" ? billingWeight(row.ordering) : 1;
      movie.features.push({ key: `${row.role}:${row.nconst}`, type: row.role, billing });
    }
    return result;
  }

  moviesWithPeople(nconsts: string[]): string[] {
    if (nconsts.length === 0) return [];
    return this.sqlite
      .query<{ tconst: string }, [string, number, number, number]>(
        "SELECT DISTINCT mp.tconst AS tconst FROM movie_people mp JOIN movies m ON m.tconst = mp.tconst WHERE mp.nconst IN (SELECT value FROM json_each(?)) AND (mp.role <> 'writer' OR mp.ordering <= ?) AND m.imdb_votes >= ? ORDER BY m.imdb_votes DESC LIMIT ?",
      )
      .all(JSON.stringify(nconsts), WRITER_MAX_ORDERING, RECOMMEND_MIN_VOTES, PEOPLE_CANDIDATE_LIMIT)
      .map((row) => row.tconst);
  }

  topBayesian(genres: string[], limit: number): string[] {
    const key = `${[...genres].sort().join("|")}#${limit}`;
    const cached = this.bayesTop.get(key);
    if (cached) return cached;
    const genreFilter =
      genres.length > 0
        ? "AND m.tconst IN (SELECT tconst FROM movie_genres WHERE genre IN (SELECT value FROM json_each(?)))"
        : "AND ? IS NOT NULL";
    const rows = this.sqlite
      .query<{ tconst: string }, [number, string, number, number, number, number]>(
        `SELECT m.tconst AS tconst FROM movies m WHERE m.imdb_votes >= ? AND m.imdb_rating IS NOT NULL ${genreFilter}
         ORDER BY (m.imdb_votes * m.imdb_rating + ? * ?) / (m.imdb_votes + ?) DESC, m.imdb_votes DESC LIMIT ?`,
      )
      .all(RECOMMEND_MIN_VOTES, json(genres), BAYES_PRIOR_VOTES, this.mean, BAYES_PRIOR_VOTES, limit)
      .map((row) => row.tconst);
    this.bayesTop.set(key, rows);
    return rows;
  }

  popular(minVotes: number, limit: number): { tconst: string; year: number }[] {
    return this.sqlite
      .query<{ tconst: string; year: number }, [number, number]>(
        "SELECT tconst, year FROM movies WHERE imdb_votes >= ? ORDER BY imdb_votes DESC, tconst LIMIT ?",
      )
      .all(minVotes, limit);
  }
}

export function splitKey(key: string): [string, string] {
  const index = key.indexOf(":");
  return [key.slice(0, index), key.slice(index + 1)];
}
