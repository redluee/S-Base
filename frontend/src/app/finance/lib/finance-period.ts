import type { FinancePeriod } from "@backend/types/finance";
import { FINANCE_CUSTOM_PERIOD_MIN_DAYS, financePeriodDays } from "@backend/shared/finance";
import { financePeriodEnd } from "./finance";
import {
  formatDateRange,
  formatMonthLabel,
  formatShortMonthLabel,
} from "./finance-format";

export const financePeriodModes: FinancePeriod[] = ["month", "year", "all", "custom"];

export interface FinancePeriodSelection {
  period: FinancePeriod;
  /** Any day in the selected month/year (YYYY-MM-DD). */
  date: string;
  /** Custom range, inclusive days (YYYY-MM-DD). Always a valid range (see `customRangeError`). */
  from: string;
  to: string;
}

export interface FinancePeriodQuery {
  period: FinancePeriod;
  date: string;
  start?: string;
}

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

export function addMonths(month: string, delta: number): string {
  const index = Number(month.slice(0, 4)) * 12 + Number(month.slice(5, 7)) - 1 + delta;
  return `${Math.floor(index / 12)}-${String((index % 12) + 1).padStart(2, "0")}`;
}

export function initialPeriodSelection(today: string): FinancePeriodSelection {
  const month = today.slice(0, 7);
  return { period: "month", date: `${month}-01`, from: `${addMonths(month, -5)}-01`, to: today };
}

function isCalendarDate(value: string): boolean {
  if (!ISO_DATE.test(value)) return false;
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

/**
 * Validation of a custom range as typed: i18n key (with `minDays` for the length rule) or null when valid.
 * Any range of at least FINANCE_CUSTOM_PERIOD_MIN_DAYS inclusive days up to today is allowed.
 */
export function customRangeError(from: string, to: string, today: string): string | null {
  if (!isCalendarDate(from) || !isCalendarDate(to)) return "finance.range.invalid";
  if (to > today) return "finance.range.future";
  if (from > to) return "finance.range.reversed";
  if (financePeriodDays(from, to) < FINANCE_CUSTOM_PERIOD_MIN_DAYS) return "finance.customPeriodTooShort";
  return null;
}

export function customRange(selection: FinancePeriodSelection): { from: string; to: string } {
  return selection.from <= selection.to
    ? { from: selection.from, to: selection.to }
    : { from: selection.to, to: selection.from };
}

export function periodQuery(selection: FinancePeriodSelection, today: string): FinancePeriodQuery {
  if (selection.period === "custom") {
    const { from, to } = customRange(selection);
    return { period: "custom", date: to > today ? today : to, start: from };
  }
  return { period: selection.period, date: financePeriodEnd(selection.period, selection.date, today) };
}

export function stepBounds(selection: FinancePeriodSelection, today: string, earliest: string) {
  if (selection.period === "month") {
    const month = selection.date.slice(0, 7);
    return { prev: month > earliest.slice(0, 7), next: month < today.slice(0, 7) };
  }
  if (selection.period === "year") {
    const year = selection.date.slice(0, 4);
    return { prev: year > earliest.slice(0, 4), next: year < today.slice(0, 4) };
  }
  return { prev: false, next: false };
}

export function stepPeriod(selection: FinancePeriodSelection, delta: number): FinancePeriodSelection {
  if (selection.period === "month")
    return { ...selection, date: `${addMonths(selection.date.slice(0, 7), delta)}-01` };
  if (selection.period === "year")
    return { ...selection, date: `${Number(selection.date.slice(0, 4)) + delta}-01-01` };
  return selection;
}

export function earliestFinanceDate(
  data: { accounts: { openingDate: string }[]; observations: { date: string }[] },
  today: string,
): string {
  let earliest = today;
  for (const account of data.accounts) if (account.openingDate && account.openingDate < earliest) earliest = account.openingDate;
  for (const observation of data.observations) if (observation.date < earliest) earliest = observation.date;
  return earliest;
}

/** "december 2026", "2026", "jan 2023 – vandaag", "3 – 9 okt 2026". */
export function periodLabel(selection: FinancePeriodSelection, earliest: string, todayLabel: string): string {
  if (selection.period === "month") return formatMonthLabel(selection.date.slice(0, 7));
  if (selection.period === "year") return selection.date.slice(0, 4);
  if (selection.period === "all") return `${formatShortMonthLabel(earliest.slice(0, 7))} – ${todayLabel}`;
  const { from, to } = customRange(selection);
  return formatDateRange(from, to);
}
