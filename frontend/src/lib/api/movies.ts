import { request as clientRequest, type Fetcher } from "./core";
import type {
  MovieDetail,
  MovieEntryInput,
  MovieEntryResult,
  MovieEntryState,
  MovieFavourite,
  MovieRecommendationQuery,
  MovieRecommendations,
  MovieSearchPage,
  MovieStats,
  MovieStatus,
  MovieSummary,
  MovieWatchInput,
  MovieWatchPatch,
  MovieWatchedPage,
  MovieWatchedQuery,
  MovieWatchlist,
  StatsPeriod,
  WatchlistSort,
} from "@backend/types/movies";

const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

function queryString(params: object): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== "") search.set(key, String(value));
  }
  const qs = search.toString();
  return qs ? `?${qs}` : "";
}

const moviePath = (tconst: string) => `/movies/movie/${encodeURIComponent(tconst)}`;

export const createMoviesApi = (request: Fetcher) => ({
  status: () => request<MovieStatus>("/movies/status"),
  search: (q: string, limit?: number, offset?: number) =>
    request<MovieSearchPage>(`/movies/search${queryString({ q, limit, offset })}`),
  movie: (tconst: string) => request<MovieDetail>(moviePath(tconst)),
  recommendations: (query: MovieRecommendationQuery = {}) =>
    request<MovieRecommendations>(`/movies/recommendations${queryString(query)}`),
  onboarding: (limit?: number) => request<MovieSummary[]>(`/movies/onboarding${queryString({ limit })}`),
  watchlist: (sort: WatchlistSort = "added") => request<MovieWatchlist>(`/movies/watchlist${queryString({ sort })}`),
  watched: (query: MovieWatchedQuery = {}) => request<MovieWatchedPage>(`/movies/watched${queryString(query)}`),
  stats: (period: StatsPeriod) => request<MovieStats>(`/movies/stats${queryString({ period })}`),
  hidden: () => request<MovieSummary[]>("/movies/hidden"),
  updateEntry: (tconst: string, input: MovieEntryInput) =>
    request<MovieEntryState>(`${moviePath(tconst)}/entry`, json("PUT", input)),
  addWatch: (tconst: string, input: MovieWatchInput) =>
    request<MovieEntryState>(`${moviePath(tconst)}/watches`, json("POST", input)),
  updateWatch: (id: number, patch: MovieWatchPatch) =>
    request<MovieEntryState>(`/movies/watches/${id}`, json("PATCH", patch)),
  removeWatch: (id: number) => request<MovieEntryResult>(`/movies/watches/${id}`, json("DELETE")),
  dismiss: (tconst: string) => request<MovieEntryState>(`${moviePath(tconst)}/dismiss`, json("PUT")),
  undismiss: (tconst: string) => request<MovieEntryResult>(`${moviePath(tconst)}/dismiss`, json("DELETE")),
  favourite: (tconst: string) => request<MovieEntryState>(`${moviePath(tconst)}/favourite`, json("PUT")),
  unfavourite: (tconst: string) => request<MovieEntryResult>(`${moviePath(tconst)}/favourite`, json("DELETE")),
  favourites: () => request<MovieFavourite[]>("/movies/favourites"),
});

export const moviesApi = createMoviesApi(clientRequest);
