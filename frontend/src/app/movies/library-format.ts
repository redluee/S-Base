import { today } from "@backend/shared/dates";
import { formatRuntime, MOVIE_MIN_WATCH_YEAR, MOVIE_RATING_MAX, MOVIE_RATING_MIN } from "@backend/shared/movies";
import type { MovieStats } from "@backend/types/movies";
import { t } from "@/lib/lang";

export const LOG_WHEN_OPTIONS = ["today", "yesterday", "pick", "unknown"] as const;
export type LogWhen = (typeof LOG_WHEN_OPTIONS)[number];

export const MIN_WATCH_DATE = `${MOVIE_MIN_WATCH_YEAR}-01-01`;
export const RATING_VALUES = Array.from(
  { length: MOVIE_RATING_MAX - MOVIE_RATING_MIN + 1 },
  (_, index) => MOVIE_RATING_MIN + index,
);

/** Lang key of the word for a rating ("Matig" … "Meesterwerk"), shared by detail, log and onboarding; `emptyKey` without a valid rating. */
export function ratingWordKey(rating: number | null, emptyKey: string): string {
  if (rating === null || rating < MOVIE_RATING_MIN || rating > MOVIE_RATING_MAX) return emptyKey;
  return `movies.rating.${rating}`;
}

/** The calendar day before `date` (`YYYY-MM-DD`), independent of time zones and DST. */
export function previousDay(date: string): string {
  const parsed = new Date(`${date}T12:00:00Z`);
  parsed.setUTCDate(parsed.getUTCDate() - 1);
  return parsed.toISOString().slice(0, 10);
}

/** The `watchedOn` value for a "Wanneer" choice: a date, or null for "Onbekend". */
export function watchDateFor(when: LogWhen, picked: string, now: Date = new Date()): string | null {
  const current = today(now);
  if (when === "today") return current;
  if (when === "yesterday") return previousDay(current);
  if (when === "pick") return picked;
  return null;
}

const monthFormat = new Intl.DateTimeFormat("nl-NL", { month: "short", timeZone: "UTC" });

/** Day and short Dutch month for a watch date ("06", "dec"), or null when the date is unknown. */
export function dayMonth(date: string | null): { day: string; month: string } | null {
  if (!date) return null;
  const parsed = new Date(`${date}T12:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return null;
  return { day: date.slice(8, 10), month: monthFormat.format(parsed).replace(".", "") };
}

/** "1 film" / "12 films". */
export function filmCount(count: number): string {
  return count === 1 ? t("movies.filmCountOne") : t("movies.filmCount", { count: String(count) });
}

/** "2023 · 2u 4m": the parts that are known. */
export function movieMeta(movie: { year: number | null; runtime: number | null }): string {
  return [movie.year ?? "", formatRuntime(movie.runtime)].filter(Boolean).join(" · ");
}

export interface GenreBar {
  genre: string;
  count: number;
  /** Bar height as a percentage of the tallest bar, at least `minPercent`. */
  percent: number;
}

export function genreBars(byGenre: MovieStats["byGenre"], minPercent = 8): GenreBar[] {
  const max = Math.max(0, ...byGenre.map((entry) => entry.count));
  return byGenre.map((entry) => ({
    ...entry,
    percent: max === 0 ? minPercent : Math.max(minPercent, Math.round((entry.count / max) * 100)),
  }));
}

/** Average rating with one decimal and a Dutch comma ("4,2"), or "–". */
export function formatAverage(value: number | null): string {
  return value === null ? "–" : value.toFixed(1).replace(".", ",");
}
