import type { movieEntries, movieWatches } from "../db/schema/movies";
import type { catalogMedia, catalogMovies } from "../modules/movies/catalog-schema";
import type { StatsPeriod, WatchlistSort } from "../shared/movies";

type CatalogMovieRow = typeof catalogMovies.$inferSelect;
type CatalogMediaRow = typeof catalogMedia.$inferSelect;
type EntryRow = typeof movieEntries.$inferSelect;
type WatchRow = typeof movieWatches.$inferSelect;

export type { StatsPeriod, WatchlistSort };

export type MovieSummary = Pick<CatalogMovieRow, "tconst" | "title" | "originalTitle" | "runtime" | "imdbRating"> &
  Pick<CatalogMediaRow, "backdropPath" | "posterPath"> & {
    year: number | null;
    imdbVotes: number;
    genres: string[];
    directors: string[];
  };

export type MovieWatch = Pick<WatchRow, "id" | "watchedOn" | "note" | "createdAt">;

export interface MovieEntryState {
  rating: EntryRow["rating"];
  onWatchlist: boolean;
  watchlistAddedAt: EntryRow["watchlistAddedAt"];
  dismissed: boolean;
  favourite: boolean;
  watches: MovieWatch[];
}

export interface MovieEntryResult {
  entry: MovieEntryState | null;
}

export interface MovieMatch {
  percent: number;
}

export interface MovieProvider {
  id: number;
  name: string;
  logoPath: string;
}

export interface MovieStreaming {
  providers: MovieProvider[];
  link: string | null;
}

export type MovieDetail = MovieSummary &
  Pick<CatalogMediaRow, "overview" | "language"> & {
    writers: string[];
    cast: string[];
    entry: MovieEntryState | null;
    match: MovieMatch | null;
    streaming: MovieStreaming | null;
  };

export interface Recommendation {
  movie: MovieSummary;
  match: MovieMatch;
}

export type TopRecommendation = Recommendation & { movie: MovieSummary & { overview: string | null } };

export interface MovieRecommendations {
  coldStart: boolean;
  top: TopRecommendation | null;
  items: Recommendation[];
  genres: string[];
  hasMore: boolean;
  listId: string;
}

export interface MovieRecommendationQuery {
  genre?: string;
  limit?: number;
  offset?: number;
  listId?: string;
}

export type MovieSearchResult = MovieSummary & { watched: boolean; onWatchlist: boolean; favourite: boolean };

export interface MovieSearchPage {
  items: MovieSearchResult[];
  hasMore: boolean;
}

export type WatchlistItem = MovieSummary & { addedAt: number; match: number | null };

export interface MovieWatchlist {
  items: WatchlistItem[];
  totalRuntime: number;
}

export type WatchedItem = MovieSummary & {
  rating: number | null;
  lastWatchedOn: string | null;
  watchCount: number;
  favourite: boolean;
};

export type MovieFavourite = MovieSummary & {
  rating: number | null;
  lastWatchedOn: string | null;
  favouritedAt: number;
};

export interface MovieWatchedPage {
  items: WatchedItem[];
  total: number;
}

export interface MovieWatchedQuery {
  limit?: number;
  offset?: number;
}

export interface MovieStats {
  total: number;
  thisYear: number;
  hours: number;
  averageRating: number | null;
  byGenre: { genre: string; count: number }[];
}

export interface MovieCatalogInfo {
  importedAt: string | null;
  movies: number;
  schemaVersion: number;
}

export interface MovieCounts {
  watched: number;
  watchlist: number;
  hidden: number;
  favourites: number;
}

export interface MovieStatus {
  catalog: MovieCatalogInfo | null;
  tmdb: boolean;
  counts: MovieCounts;
}

export interface MovieEntryInput {
  rating?: number | null;
  onWatchlist?: boolean;
}

export interface MovieWatchInput {
  watchedOn: string | null;
  note?: string | null;
  rating?: number | null;
  favourite?: boolean;
}

export interface MovieWatchPatch {
  watchedOn?: string | null;
  note?: string | null;
}

export interface MovieLibraryEntry {
  tconst: string;
  title: string;
  year: number | null;
  rating: number | null;
  onWatchlist: boolean;
  dismissed: boolean;
  favourite: boolean;
  watchCount: number;
}
