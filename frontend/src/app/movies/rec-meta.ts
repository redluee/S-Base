import { formatRuntime } from "@backend/shared/movies";
import type { MovieSummary } from "@backend/types/movies";
import { genreLabel } from "./library-genres";

/** "2023 · Drama · 2u 4m · Wim Wenders" (whichever parts exist, the genre in Dutch). */
export function recMeta(
  movie: Pick<MovieSummary, "year" | "genres" | "runtime" | "directors">,
  withDirector = true,
): string {
  return [
    movie.year,
    movie.genres[0] ? genreLabel(movie.genres[0]) : null,
    formatRuntime(movie.runtime),
    withDirector ? movie.directors[0] : null,
  ]
    .filter((part) => part !== null && part !== undefined && part !== "")
    .join(" · ");
}
