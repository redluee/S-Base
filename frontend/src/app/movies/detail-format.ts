import type { MovieWatch } from "@backend/types/movies";
import { genreLabel } from "./library-genres";

const watchDateFormat = new Intl.DateTimeFormat("nl-NL", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });

/** Dutch name of an ISO 639-1 language code ("ja" → "Japans"); the code itself when unknown, "" without one. */
export function languageName(code: string | null | undefined, locale = "nl"): string {
  if (!code) return "";
  try {
    const name = new Intl.DisplayNames([locale], { type: "language" }).of(code);
    if (!name || name === code) return code.toUpperCase();
    return name.charAt(0).toLocaleUpperCase(locale) + name.slice(1);
  } catch {
    return code.toUpperCase();
  }
}

/** "12 mrt 2025" for a `YYYY-MM-DD` watch date, or null for an undated watch. */
export function formatWatchDate(date: string | null): string | null {
  if (!date) return null;
  const parsed = new Date(`${date}T12:00:00Z`);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(parsed.getTime())) return date;
  return watchDateFormat.format(parsed).replaceAll(".", "");
}

/** Eyebrow above the title: "Komedie · 2023" (first genre in Dutch and year, whichever exist). */
export function genreYearLine(genres: string[], year: number | null): string {
  return [genres[0] ? genreLabel(genres[0]) : null, year].filter((part) => part !== null && part !== "").join(" · ");
}

/** True when the text uses only Latin script (plus digits, punctuation and spaces): italics suit it. */
export function isLatinScript(text: string): boolean {
  return /^[\p{Script=Latin}\p{Script=Common}\p{Script=Inherited}]*$/u.test(text);
}

/**
 * Watch history for display: newest dated watch first, undated ("ooit gezien") watches last.
 * `first` marks the earliest watch, so every other one reads as a rewatch.
 */
export function historyOrder(watches: MovieWatch[]): (MovieWatch & { first: boolean })[] {
  const chronological = [...watches].sort((a, b) => {
    if (a.watchedOn === b.watchedOn) return a.createdAt - b.createdAt || a.id - b.id;
    if (a.watchedOn === null) return 1;
    if (b.watchedOn === null) return -1;
    return a.watchedOn < b.watchedOn ? -1 : 1;
  });
  const firstId = chronological.find((watch) => watch.watchedOn !== null)?.id ?? chronological[0]?.id;
  const dated = chronological.filter((watch) => watch.watchedOn !== null).reverse();
  const undated = chronological.filter((watch) => watch.watchedOn === null);
  return [...dated, ...undated].map((watch) => ({ ...watch, first: watch.id === firstId }));
}
