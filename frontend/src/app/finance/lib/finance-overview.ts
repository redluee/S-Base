import type { FinancePeriod } from "@backend/types/finance";
import { formatDayMonth, formatDayMonthYear, formatMoney, formatShortMonthLabel } from "./finance-format";

/** Chart coordinate space (SVG viewBox) and resolution, as in the design. */
export const CHART_WIDTH = 1000;
export const CHART_HEIGHT = 400;
export const CHART_SAMPLES = 361;
const CHART_TOP = 24;

/** Hero total: exact cents, a true minus for a negative balance, "—" when unknown. */
export function totalText(cents: number | null): string {
  return formatMoney(cents);
}

/** Approximate advance width (in em) of a Space Grotesk bold tabular figure string at -0.045em tracking. */
export function figureWidthEm(text: string): number {
  let width = 0;
  for (const char of text) width += /\d/.test(char) ? 0.58 : /[.,\s]/.test(char) ? 0.24 : 0.62;
  return width;
}

/**
 * Font size that keeps a figure on one line inside its `@container`: the token size, or smaller when
 * the text would not fit the container width (e.g. "−€ 12.345,67" on a 320px screen).
 */
export function fitFigureSize(text: string, max: string): string {
  const em = Math.max(1, figureWidthEm(text) * 1.04);
  return `min(${max}, calc(100cqi / ${em.toFixed(2)}))`;
}

/** Fills unknown days with the nearest earlier known balance (leading gaps take the first known one). */
export function filledBalances(values: (number | null)[]): number[] | null {
  const first = values.find((value): value is number => value !== null);
  if (first === undefined) return null;
  let last = first;
  return values.map((value) => (last = value ?? last));
}

export interface ChartScale {
  /** Lowest balance. */
  lo: number;
  base: number;
  hi: number;
  range: number;
}

/** Leaves 45% of the span as floor below the lowest balance so the area reads as a landscape. */
export function chartScale(values: number[]): ChartScale {
  const lo = Math.min(...values);
  const hi = Math.max(...values);
  const span = hi - lo || Math.max(Math.abs(hi) * 0.1, 10000);
  const base = lo - span * 0.45;
  const top = hi === lo ? hi + span * 0.55 : hi;
  return { lo, base, hi: top, range: top - base };
}

export function chartY(value: number, scale: ChartScale): number {
  return CHART_TOP + (1 - (value - scale.base) / scale.range) * (CHART_HEIGHT - CHART_TOP);
}

/** Resamples the daily balances to a fixed number of y coordinates, so periods of any length tween into each other. */
export function chartYs(values: number[], scale: ChartScale, samples = CHART_SAMPLES): number[] {
  const count = values.length;
  return Array.from({ length: samples }, (_, index) => {
    const position = count > 1 ? (index / (samples - 1)) * (count - 1) : 0;
    const left = Math.floor(position);
    const value = values[left] + (values[Math.min(left + 1, count - 1)] - values[left]) * (position - left);
    return chartY(value, scale);
  });
}

/** Round gridline values (about four) between the floor and the highest balance; negative only when a balance is. */
export function chartTicks(scale: ChartScale): number[] {
  const raw = scale.range / 4;
  if (!(raw > 0)) return [];
  const magnitude = 10 ** Math.floor(Math.log10(raw));
  const ratio = raw / magnitude;
  const step = (ratio < 1.5 ? 1 : ratio < 3.5 ? 2 : ratio < 7.5 ? 5 : 10) * magnitude;
  const ticks: number[] = [];
  const floor = Math.min(0, scale.lo);
  for (let value = Math.ceil(scale.base / step) * step; value <= scale.hi; value += step)
    if (value >= floor) ticks.push(Math.round(value) || 0);
  return ticks;
}

/** y coordinate at a fraction (0..1) of the chart width. */
export function yAt(ys: number[], fraction: number): number {
  if (!ys.length) return CHART_HEIGHT;
  const position = Math.min(1, Math.max(0, fraction)) * (ys.length - 1);
  const left = Math.floor(position);
  return ys[left] + (ys[Math.min(left + 1, ys.length - 1)] - ys[left]) * (position - left);
}

export function linePoints(ys: number[]): string {
  const last = Math.max(1, ys.length - 1);
  return ys.map((y, index) => `${((index / last) * CHART_WIDTH).toFixed(1)},${y.toFixed(1)}`).join(" ");
}

export function areaPoints(line: string): string {
  return `0,${CHART_HEIGHT} ${line} ${CHART_WIDTH},${CHART_HEIGHT}`;
}

/** Percentage of the chart height for an absolutely positioned overlay. */
export function chartTop(y: number): string {
  return `${((y / CHART_HEIGHT) * 100).toFixed(2)}%`;
}

/** Day index under a pointer at `fraction` of the chart width. */
export function scrubIndex(fraction: number, days: number): number {
  if (days <= 1) return 0;
  return Math.round(Math.min(1, Math.max(0, fraction)) * (days - 1));
}

/** Keyboard stepping: starts from the far end in the step direction when nothing is selected. */
export function stepScrub(current: number | null, delta: number, days: number): number {
  const at = current === null ? (delta < 0 ? days - 1 : 0) : current + delta;
  return Math.max(0, Math.min(days - 1, at));
}

export function scrubFraction(index: number, days: number): number {
  return days > 1 ? index / (days - 1) : 1;
}

/** Left offset of the 180px scrub card: right of the cursor in the left half, left of it in the right half. */
export function scrubCardLeft(fraction: number): string {
  const percent = (fraction * 100).toFixed(3);
  return fraction < 0.5
    ? `clamp(0px, calc(${percent}% + 16px), calc(100% - 180px))`
    : `clamp(0px, calc(${percent}% - 196px), calc(100% - 180px))`;
}

/** Balance change on one day: against the previous day, or the period's opening balance for the first day. */
export function dayChange(values: (number | null)[], index: number, opening: number | null): number | null {
  const current = values[index];
  const previous = index > 0 ? values[index - 1] : opening;
  return current === null || current === undefined || previous === null || previous === undefined
    ? null
    : current - previous;
}

/** Labels under the chart's left and right edge, per period mode. */
export function chartEdgeLabels(
  period: FinancePeriod,
  startDate: string,
  endDate: string,
  today: string,
  todayWord: string,
): { start: string; end: string } {
  const isNow = endDate >= today;
  if (period === "month") {
    const end = formatDayMonth(endDate);
    return { start: formatDayMonth(startDate), end: isNow ? `${todayWord}, ${end}` : end };
  }
  if (period === "custom")
    return { start: formatDayMonthYear(startDate), end: isNow ? todayWord : formatDayMonthYear(endDate) };
  return {
    start: formatShortMonthLabel(startDate),
    end: isNow ? todayWord : formatShortMonthLabel(endDate),
  };
}

/** Days left in the budget month after today, or null when the month is over. */
export function budgetDaysLeft(month: string, today: string): number | null {
  if (month < today.slice(0, 7)) return null;
  if (month > today.slice(0, 7)) return new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5, 7)), 0)).getUTCDate();
  const days = new Date(Date.UTC(Number(today.slice(0, 4)), Number(today.slice(5, 7)), 0)).getUTCDate();
  return days - Number(today.slice(8, 10));
}

/** Share of the budget spent, 0..100 (a zero budget counts as fully spent). */
export function spentPercent(spentCents: number, limitCents: number): number {
  if (limitCents <= 0) return 100;
  return Math.min(1, Math.max(0, spentCents / limitCents)) * 100;
}

/** Back-out easing used for shapes in the design. */
export function easeBack(progress: number): number {
  const c1 = 1.15;
  const c3 = c1 + 1;
  return 1 + c3 * (progress - 1) ** 3 + c1 * (progress - 1) ** 2;
}

/** Cubic-out easing used for figures in the design. */
export function easeCubic(progress: number): number {
  return 1 - (1 - progress) ** 3;
}
