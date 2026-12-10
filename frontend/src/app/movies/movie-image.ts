import { tmdbImageUrl, type TmdbImageSize } from "@backend/shared/movies";
import type { MovieSummary } from "@backend/types/movies";

export type MovieArtMovie = Pick<MovieSummary, "tconst" | "backdropPath" | "posterPath">;

/** The movie's image: the backdrop, falling back to the poster (spec §1); null without either. */
export function movieImageUrl(movie: MovieArtMovie, size: TmdbImageSize): string | null {
  return tmdbImageUrl(movie.backdropPath ?? movie.posterPath, size);
}
