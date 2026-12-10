import type { MovieStatus, MovieSummary } from "@backend/types/movies";
import type { MovieTab } from "./movie-tabs";

/** Props the shell (`client.tsx`) passes to every tab screen. */
export interface MoviesScreenProps {
  /** Latest `/movies/status` (catalogue info, TMDB flag, counts). */
  status: MovieStatus;
  /** Bumped after every library mutation anywhere in the module; screens refetch when it changes. */
  revision: number;
  /** Call after a mutation: bumps `revision` and reloads the status counts. */
  onChanged: () => void;
  /** Opens the Log sheet, optionally preselecting a movie (skips the search step). */
  openLog: (movie?: MovieSummary | null) => void;
  /** Opens the search sheet (results with Watchlist and Gezien actions). */
  openSearch: () => void;
  goTo: (tab: MovieTab) => void;
}
