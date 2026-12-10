import type { movieEntries } from "../../db/schema";
import { today } from "../../shared/dates";
import { isMovieGenre, isValidNote, isValidRating, isValidWatchDate, type MovieGenre } from "../../shared/movies";
import type { MovieEntryState, MovieSummary } from "../../types/movies";
import { ValidationError } from "../../utils/errors";

export type EntryRow = typeof movieEntries.$inferSelect;

export const EMPTY_ENTRY_STATE: MovieEntryState = {
  rating: null,
  onWatchlist: false,
  watchlistAddedAt: null,
  dismissed: false,
  favourite: false,
  watches: [],
};

export function checkRating(rating: number | null | undefined): void {
  if (rating === undefined || rating === null) return;
  if (!isValidRating(rating)) throw new ValidationError("movies.invalidRating");
}

export function checkGenre(genre: string | undefined): MovieGenre | undefined {
  if (genre === undefined) return undefined;
  if (!isMovieGenre(genre)) throw new ValidationError("movies.invalidGenre");
  return genre;
}

export function checkWatchDate(watchedOn: string | null | undefined, now: Date = new Date()): void {
  if (watchedOn === undefined || watchedOn === null) return;
  if (!isValidWatchDate(watchedOn, today(now))) throw new ValidationError("movies.invalidDate");
}

export function normalizeNote(note: string | null | undefined): string | null | undefined {
  if (note === undefined || note === null) return note;
  const trimmed = note.trim();
  if (!isValidNote(trimmed)) throw new ValidationError("movies.noteTooLong");
  return trimmed === "" ? null : trimmed;
}

export function isEmptyEntry(
  entry: Pick<EntryRow, "rating" | "onWatchlist" | "dismissedAt">,
  watches: number,
): boolean {
  return watches === 0 && entry.rating === null && !entry.onWatchlist && entry.dismissedAt === null;
}

export function snapshotSummary(entry: Pick<EntryRow, "tconst" | "title" | "year">): MovieSummary {
  return {
    tconst: entry.tconst,
    title: entry.title,
    originalTitle: entry.title,
    year: entry.year,
    runtime: null,
    imdbRating: null,
    imdbVotes: 0,
    genres: [],
    directors: [],
    backdropPath: null,
    posterPath: null,
  };
}

export function withoutImages(summaries: MovieSummary[]): string[] {
  return summaries.filter((movie) => !movie.backdropPath && !movie.posterPath).map((movie) => movie.tconst);
}
