/**
 * The finance module's only formatters for money, counts and dates (Dutch, nl-NL).
 * Money is always shown to the exact cent; the sign comes from the value itself, never from the caller,
 * so a negative balance can not be shown as positive. Only `formatAxisMoney` (chart axis ticks) rounds.
 */

/** True minus sign (U+2212), used for every negative amount. */
export const MINUS = "−";
/** Placeholder for a missing value. */
export const EMPTY_VALUE = "—";

const euro = new Intl.NumberFormat("nl-NL", {
  style: "currency",
  currency: "EUR",
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});
const count = new Intl.NumberFormat("nl-NL", { maximumFractionDigits: 0 });
const axisDecimal = new Intl.NumberFormat("nl-NL", { maximumFractionDigits: 1 });

function cents(value: number): number {
  return Math.round(value);
}

/** Absolute amount, exact cents, no sign: "€ 1.234,56". */
export function formatAbsMoney(value: number): string {
  return euro.format(Math.abs(cents(value)) / 100);
}

/** Exact amount with a true minus for negatives: "€ 1.234,56", "−€ 12,05"; null → "—". */
export function formatMoney(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return EMPTY_VALUE;
  return `${cents(value) < 0 ? MINUS : ""}${formatAbsMoney(value)}`;
}

/** Change/net amount with an explicit sign: "+€ 12,00", "−€ 3,50". Zero is "€ 0,00", or "+€ 0,00" with `zero: "plus"`. */
export function formatSignedMoney(value: number | null | undefined, options: { zero?: "plain" | "plus" } = {}): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return EMPTY_VALUE;
  const rounded = cents(value);
  const sign = rounded > 0 ? "+" : rounded < 0 ? MINUS : options.zero === "plus" ? "+" : "";
  return `${sign}${formatAbsMoney(rounded)}`;
}

/** An outgoing amount (spending), whatever sign it is stored with: "−€ 45,99"; zero is "€ 0,00". */
export function formatOutgoingMoney(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return EMPTY_VALUE;
  return `${cents(value) === 0 ? "" : MINUS}${formatAbsMoney(value)}`;
}

/** Compact chart axis tick ONLY (rounded): "€850", "€12,4k", "−€1,2k". Never use for amounts. */
export function formatAxisMoney(value: number): string {
  const euros = Math.abs(value) / 100;
  if (euros >= 1000) return `${value < 0 ? MINUS : ""}€${axisDecimal.format(Math.round(euros / 100) / 10)}k`;
  const whole = Math.round(euros);
  return `${value < 0 && whole > 0 ? MINUS : ""}€${whole}`;
}

/** Whole number with Dutch grouping: "1.234". */
export function formatCount(value: number): string {
  return count.format(value);
}

const at = (date: string) => new Date(`${date.length === 7 ? `${date}-01` : date}T12:00:00Z`);
const clean = (text: string) => text.replace(/\./g, "");
const valid = (date: string | null | undefined): date is string => !!date && /^\d{4}-\d{2}(-\d{2})?$/.test(date);

const dayLabel = new Intl.DateTimeFormat("nl-NL", { weekday: "short", day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
const dayMonth = new Intl.DateTimeFormat("nl-NL", { day: "numeric", month: "short", timeZone: "UTC" });
const dayMonthYear = new Intl.DateTimeFormat("nl-NL", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
const monthLong = new Intl.DateTimeFormat("nl-NL", { month: "long", year: "numeric", timeZone: "UTC" });
const monthShort = new Intl.DateTimeFormat("nl-NL", { month: "short", year: "numeric", timeZone: "UTC" });
const monthName = new Intl.DateTimeFormat("nl-NL", { month: "long", timeZone: "UTC" });

function format(formatter: Intl.DateTimeFormat, date: string | null | undefined): string {
  return valid(date) ? clean(formatter.format(at(date))) : EMPTY_VALUE;
}

/** "vr 23 okt 2026" */
export function formatDayLabel(date: string | null | undefined): string {
  return format(dayLabel, date);
}
/** "23 okt" */
export function formatDayMonth(date: string | null | undefined): string {
  return format(dayMonth, date);
}
/** "23 okt 2026" */
export function formatDayMonthYear(date: string | null | undefined): string {
  return format(dayMonthYear, date);
}
/** "23-10-2026" (no timezone conversion). */
export function formatNumericDate(date: string | null | undefined): string {
  return valid(date) && date.length === 10 ? date.split("-").reverse().join("-") : EMPTY_VALUE;
}
/** "oktober 2026" (accepts YYYY-MM or YYYY-MM-DD). */
export function formatMonthLabel(month: string | null | undefined): string {
  return format(monthLong, month);
}
/** "okt 2026" */
export function formatShortMonthLabel(month: string | null | undefined): string {
  return format(monthShort, month);
}
/** "oktober" */
export function formatMonthName(month: string | null | undefined): string {
  return format(monthName, month);
}

/** Inclusive day range: "3 – 9 okt 2026", "28 sep – 9 okt 2026", "28 dec 2025 – 9 jan 2026", "9 okt 2026". */
export function formatDateRange(from: string, to: string): string {
  if (!valid(from) || !valid(to)) return EMPTY_VALUE;
  if (from === to) return formatDayMonthYear(from);
  if (from.slice(0, 4) !== to.slice(0, 4)) return `${formatDayMonthYear(from)} – ${formatDayMonthYear(to)}`;
  if (from.slice(0, 7) === to.slice(0, 7)) return `${Number(from.slice(8, 10))} – ${formatDayMonthYear(to)}`;
  return `${formatDayMonth(from)} – ${formatDayMonthYear(to)}`;
}
