import { isCalendarDate } from "./dates";

export const MOVIE_RATING_MIN = 1;
export const MOVIE_RATING_MAX = 5;
export const MOVIE_NOTE_MAX = 500;
export const MOVIE_MIN_WATCH_YEAR = 1888;
export const CATALOG_MIN_VOTES = 500;
export const RECOMMEND_MIN_VOTES = 5000;
export const ONBOARDING_MIN_VOTES = 50_000;
export const COLD_START_MIN_SIGNALS = 5;
export const RECOMMENDATION_LIMIT = 30;
export const RECOMMENDATION_LIMIT_MAX = 50;
export const RECOMMENDATION_DEPTH = 200;
export const RECOMMENDATION_GENRE_COUNT = 4;
export const ONBOARDING_LIMIT_MAX = 30;
export const SEARCH_QUERY_MAX = 100;
export const SEARCH_LIMIT_MAX = 25;
export const SEARCH_OFFSET_MAX = 200;
export const WATCHED_PAGE_SIZE = 50;
export const WATCHED_PAGE_SIZE_MAX = 200;
export const MATCH_PERCENT_MIN = 1;
export const MATCH_PERCENT_MAX = 99;

export type MovieFeatureType = "director" | "writer" | "actor" | "genre" | "decade";

export const WATCHLIST_SORTS = ["added", "match", "runtime"] as const;
export type WatchlistSort = (typeof WATCHLIST_SORTS)[number];

export const STATS_PERIODS = ["year", "all"] as const;
export type StatsPeriod = (typeof STATS_PERIODS)[number];

export const MOVIE_GENRES = [
  "Action",
  "Adult",
  "Adventure",
  "Animation",
  "Biography",
  "Comedy",
  "Crime",
  "Documentary",
  "Drama",
  "Family",
  "Fantasy",
  "Film-Noir",
  "Game-Show",
  "History",
  "Horror",
  "Music",
  "Musical",
  "Mystery",
  "News",
  "Reality-TV",
  "Romance",
  "Sci-Fi",
  "Short",
  "Sport",
  "Talk-Show",
  "Thriller",
  "War",
  "Western",
] as const;
export type MovieGenre = (typeof MOVIE_GENRES)[number];

export const MOVIE_PERSON_ROLES = ["director", "writer", "actor"] as const;
export type MoviePersonRole = (typeof MOVIE_PERSON_ROLES)[number];

export const TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/";
export const TMDB_IMAGE_SIZES = ["w92", "w342", "w780", "w1280"] as const;
export const WATCH_PROVIDER_REGION = "NL";
export type TmdbImageSize = (typeof TMDB_IMAGE_SIZES)[number];

const TCONST_PATTERN = /^tt\d{7,9}$/;

export function isValidRating(value: unknown): value is number {
  return Number.isInteger(value) && (value as number) >= MOVIE_RATING_MIN && (value as number) <= MOVIE_RATING_MAX;
}

export function isValidTconst(value: unknown): value is string {
  return typeof value === "string" && TCONST_PATTERN.test(value);
}

export function isWatchlistSort(value: unknown): value is WatchlistSort {
  return typeof value === "string" && (WATCHLIST_SORTS as readonly string[]).includes(value);
}

export function isMovieGenre(value: unknown): value is MovieGenre {
  return typeof value === "string" && (MOVIE_GENRES as readonly string[]).includes(value);
}

export function isStatsPeriod(value: unknown): value is StatsPeriod {
  return typeof value === "string" && (STATS_PERIODS as readonly string[]).includes(value);
}

export function isValidWatchDate(value: unknown, today: string): value is string {
  return isCalendarDate(value) && value >= `${MOVIE_MIN_WATCH_YEAR}-01-01` && value <= today;
}

export function isValidNote(value: unknown): value is string {
  return typeof value === "string" && value.length <= MOVIE_NOTE_MAX;
}

export function tmdbImageUrl(path: string | null | undefined, size: TmdbImageSize): string | null {
  if (!path) return null;
  return `${TMDB_IMAGE_BASE}${size}${path.startsWith("/") ? path : `/${path}`}`;
}

export function formatRuntime(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined || !Number.isFinite(minutes) || minutes <= 0) return "";
  const total = Math.round(minutes);
  const hours = Math.floor(total / 60);
  const rest = total % 60;
  if (hours === 0) return `${rest}m`;
  return rest === 0 ? `${hours}u` : `${hours}u ${rest}m`;
}

export function movieDecade(year: number): number {
  return Math.floor(year / 10) * 10;
}
