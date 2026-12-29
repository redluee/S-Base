import { today } from "@backend/shared/dates";

/** A date the way people type it, with at least a month. */
export interface TypedDate {
  day?: number;
  month: number;
  year?: number;
}

const MONTHS = [
  "januari",
  "februari",
  "maart",
  "april",
  "mei",
  "juni",
  "juli",
  "augustus",
  "september",
  "oktober",
  "november",
  "december",
];

/** 12 for "december", "dec" and "dec."; 0 when it is not a month. */
function monthNumber(word: string): number {
  const name = word.replace(/\.$/, "");
  if (name === "mrt") return 3;
  return name.length < 3 ? 0 : MONTHS.findIndex((month) => month.startsWith(name)) + 1;
}

const isDay = (day: number) => day >= 1 && day <= 31;

/** "20-12-2026", "20/12/26" or "20-12". */
function readNumbers(word: string): TypedDate | null {
  const [, day, month, year] = (/^(\d{1,2})[-/](\d{1,2})(?:[-/](\d{4}|\d{2}))?$/.exec(word) ?? []).map(Number);
  if (!day || !month || !isDay(day) || month > 12) return null;
  return { day, month, year: year ? (year < 100 ? 2000 + year : year) : undefined };
}

/**
 * Takes a date like "20 dec", "december 2026" or "20-12-2026" out of a search: the date, how it was written in one piece,
 * and the other words. Null when there is none in it.
 */
export function takeDate(query: string): { date: TypedDate; written: string; rest: string } | null {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  const taken = (date: TypedDate, from: number, to: number) => ({
    date,
    written: words.slice(from, to + 1).join(""),
    rest: [...words.slice(0, from), ...words.slice(to + 1)].join(" "),
  });
  for (const [index, word] of words.entries()) {
    const numbers = readNumbers(word);
    if (numbers) return taken(numbers, index, index);
    const month = monthNumber(word);
    if (!month) continue;
    const before = words[index - 1] ?? "";
    const after = words[index + 1] ?? "";
    const day = /^\d{1,2}$/.test(before) && isDay(Number(before)) ? Number(before) : undefined;
    const year = /^\d{4}$/.test(after) ? Number(after) : undefined;
    return taken({ day, month, year }, day ? index - 1 : index, year ? index + 1 : index);
  }
  return null;
}

export function isOnDate(timestamp: number, date: TypedDate): boolean {
  const [year, month, day] = today(new Date(timestamp)).split("-").map(Number);
  return month === date.month && (date.day ?? day) === day && (date.year ?? year) === year;
}
