import type { FetchLike } from "./movies-import-tsv";

export const TMDB_API_BASE = "https://api.themoviedb.org/3";
export const TMDB_REQUEST_TIMEOUT_MS = 15_000;
export const DEFAULT_RETRY_AFTER_MS = 2000;

export interface TmdbCredentials {
  apiKey?: string;
  readToken?: string;
}

export interface TmdbMovie {
  tmdbId: number | null;
  titleEn: string | null;
  overview: string | null;
  language: string | null;
  backdropPath: string | null;
  posterPath: string | null;
}

export type TmdbResult =
  | { kind: "found"; movie: TmdbMovie }
  | { kind: "missing" }
  | { kind: "error" }
  | { kind: "rateLimited"; retryAfterMs: number };

export function tmdbRequest(
  path: string,
  query: Record<string, string>,
  credentials: TmdbCredentials,
): { url: string; init: RequestInit } {
  const params = new URLSearchParams(query);
  const headers: Record<string, string> = { accept: "application/json" };
  if (credentials.readToken) headers.authorization = `Bearer ${credentials.readToken}`;
  else if (credentials.apiKey) params.set("api_key", credentials.apiKey);
  const search = params.size > 0 ? `?${params}` : "";
  return { url: `${TMDB_API_BASE}${path}${search}`, init: { headers } };
}

export function tmdbFindRequest(tconst: string, credentials: TmdbCredentials): { url: string; init: RequestInit } {
  return tmdbRequest(
    `/find/${encodeURIComponent(tconst)}`,
    { external_source: "imdb_id", language: "en-US" },
    credentials,
  );
}

export function retryAfterMs(header: string | null): number {
  if (!header) return DEFAULT_RETRY_AFTER_MS;
  const seconds = Number(header);
  if (Number.isFinite(seconds) && seconds >= 0) return Math.min(seconds * 1000, 60_000);
  const date = Date.parse(header);
  return Number.isNaN(date) ? DEFAULT_RETRY_AFTER_MS : Math.min(Math.max(0, date - Date.now()), 60_000);
}

function text(value: unknown): string | null {
  return typeof value === "string" && value.trim() !== "" ? value : null;
}

export function parseFindResponse(body: unknown): TmdbResult {
  if (!body || typeof body !== "object") return { kind: "error" };
  const results = (body as { movie_results?: unknown }).movie_results;
  if (!Array.isArray(results)) return { kind: "error" };
  const first: unknown = results[0];
  if (!first || typeof first !== "object") return { kind: "missing" };
  const movie = first as Record<string, unknown>;
  return {
    kind: "found",
    movie: {
      tmdbId: typeof movie.id === "number" ? movie.id : null,
      titleEn: text(movie.title),
      overview: text(movie.overview),
      language: text(movie.original_language),
      backdropPath: text(movie.backdrop_path),
      posterPath: text(movie.poster_path),
    },
  };
}

export async function tmdbFind(fetcher: FetchLike, tconst: string, credentials: TmdbCredentials): Promise<TmdbResult> {
  const { url, init } = tmdbFindRequest(tconst, credentials);
  try {
    const response = await fetcher(url, { ...init, signal: AbortSignal.timeout(TMDB_REQUEST_TIMEOUT_MS) });
    if (response.status === 429)
      return { kind: "rateLimited", retryAfterMs: retryAfterMs(response.headers.get("retry-after")) };
    if (response.status === 404) return { kind: "missing" };
    if (!response.ok) return { kind: "error" };
    return parseFindResponse(await response.json());
  } catch {
    return { kind: "error" };
  }
}
