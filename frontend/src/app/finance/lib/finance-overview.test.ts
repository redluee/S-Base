import { describe, expect, it } from "bun:test";
import {
  CHART_HEIGHT,
  CHART_SAMPLES,
  areaPoints,
  budgetDaysLeft,
  chartEdgeLabels,
  chartScale,
  chartTicks,
  chartY,
  chartYs,
  dayChange,
  easeBack,
  easeCubic,
  figureWidthEm,
  filledBalances,
  fitFigureSize,
  linePoints,
  scrubCardLeft,
  scrubIndex,
  spentPercent,
  stepScrub,
  totalText,
  yAt,
} from "./finance-overview";

const plain = (text: string) => text.replace(/\s/g, " ");

describe("Overview figures", () => {
  it("keeps a negative total negative and exact (regression)", () => {
    expect(plain(totalText(-123456))).toBe("−€ 1.234,56");
    expect(plain(totalText(-5))).toBe("−€ 0,05");
    expect(plain(totalText(1234550))).toBe("€ 12.345,50");
    expect(totalText(null)).toBe("—");
  });
  it("shrinks long figures to the container width", () => {
    expect(figureWidthEm("€ 12.345,67")).toBeGreaterThan(figureWidthEm("€ 5,00"));
    expect(fitFigureSize("€ 5,00", "var(--text-fin-hero)")).toMatch(/^min\(var\(--text-fin-hero\), calc\(100cqi \/ [\d.]+\)\)$/);
  });
});

describe("Balance chart geometry", () => {
  it("fills unknown days from the nearest known balance", () => {
    expect(filledBalances([null, 5, null, 7])).toEqual([5, 5, 5, 7]);
    expect(filledBalances([null, null])).toBeNull();
  });
  it("keeps the line inside the chart with a floor below the lowest balance", () => {
    const scale = chartScale([100000, 200000]);
    expect(chartY(200000, scale)).toBeCloseTo(24);
    const low = chartY(100000, scale);
    expect(low).toBeGreaterThan(24);
    expect(low).toBeLessThan(CHART_HEIGHT);
  });
  it("draws a steady balance as a level line in the middle area", () => {
    const scale = chartScale([50000, 50000]);
    const y = chartY(50000, scale);
    expect(Number.isFinite(y)).toBe(true);
    expect(y).toBeGreaterThan(24);
    expect(y).toBeLessThan(CHART_HEIGHT);
  });
  it("resamples any number of days to a fixed sample count", () => {
    const scale = chartScale([0, 1000]);
    const ys = chartYs([0, 1000], scale);
    expect(ys).toHaveLength(CHART_SAMPLES);
    expect(ys[0]).toBeCloseTo(chartY(0, scale));
    expect(ys[CHART_SAMPLES - 1]).toBeCloseTo(chartY(1000, scale));
    expect(ys[180]).toBeCloseTo(chartY(500, scale));
    expect(chartYs([42], scale)).toHaveLength(CHART_SAMPLES);
  });
  it("places round, non-negative ticks up to the highest balance", () => {
    const scale = chartScale([800000, 1200000]);
    const ticks = chartTicks(scale);
    expect(ticks.length).toBeGreaterThanOrEqual(2);
    expect(ticks.every((tick) => tick >= 0 && tick <= scale.hi)).toBe(true);
    const step = ticks[1] - ticks[0];
    expect(ticks.every((tick) => tick % step === 0)).toBe(true);
  });
  it("places ticks below zero for negative balances", () => {
    const scale = chartScale([-300000, -100000]);
    const ticks = chartTicks(scale);
    expect(ticks.length).toBeGreaterThanOrEqual(2);
    expect(ticks.every((tick) => tick < 0 && tick >= scale.lo && tick <= scale.hi)).toBe(true);
  });
  it("puts the lowest balance on the bottom edge and rounds the top gridline up", () => {
    const scale = chartScale([812345, 1187654]);
    expect(scale.base).toBe(812345);
    expect(chartY(812345, scale)).toBeCloseTo(CHART_HEIGHT - 2);
    expect(scale.hi).toBe(1200000);
    expect(chartY(scale.hi, scale)).toBeCloseTo(24);
    expect(chartTicks(scale)).toEqual([900000, 1000000, 1100000, 1200000]);
  });
  it("spreads ticks evenly with at most five gridlines", () => {
    for (const values of [[0, 1], [1234, 98765], [-50000, 1450000], [10, 10000000], [-999999, -1]]) {
      const scale = chartScale(values);
      const ticks = chartTicks(scale);
      expect(ticks.length).toBeGreaterThanOrEqual(2);
      expect(ticks.length).toBeLessThanOrEqual(5);
      expect(ticks.at(-1)).toBe(scale.hi);
      expect(ticks[0]).toBeGreaterThanOrEqual(scale.base);
      expect(ticks.every((tick, index) => index === 0 || tick - ticks[index - 1] === scale.step)).toBe(true);
    }
  });
  it("interpolates y at a fraction and builds line and area points", () => {
    expect(yAt([0, 100], 0.25)).toBe(25);
    expect(yAt([], 0.5)).toBe(CHART_HEIGHT);
    const line = linePoints([10, 20, 30]);
    expect(line).toBe("0.0,10.0 500.0,20.0 1000.0,30.0");
    expect(areaPoints(line)).toBe(`0,400 ${line} 1000,400`);
  });
});

describe("Scrubbing", () => {
  it("maps a pointer fraction to a day and clamps it", () => {
    expect(scrubIndex(0.5, 31)).toBe(15);
    expect(scrubIndex(-1, 31)).toBe(0);
    expect(scrubIndex(2, 31)).toBe(30);
    expect(scrubIndex(0.7, 1)).toBe(0);
  });
  it("steps with the keyboard from the far end when nothing is selected", () => {
    expect(stepScrub(null, -1, 10)).toBe(9);
    expect(stepScrub(null, 1, 10)).toBe(0);
    expect(stepScrub(4, 1, 10)).toBe(5);
    expect(stepScrub(0, -1, 10)).toBe(0);
    expect(stepScrub(9, 1, 10)).toBe(9);
  });
  it("puts the card on the open side of the cursor", () => {
    expect(scrubCardLeft(0.2)).toContain("+ 16px");
    expect(scrubCardLeft(0.8)).toContain("- 196px");
  });
  it("computes the change of a day against the previous day or the opening balance", () => {
    expect(dayChange([100, 150, null], 1, 0)).toBe(50);
    expect(dayChange([100, 150], 0, 80)).toBe(20);
    expect(dayChange([100, null], 1, 0)).toBeNull();
    expect(dayChange([100], 0, null)).toBeNull();
  });
});

describe("Overview labels", () => {
  it("labels the chart edges per period", () => {
    expect(chartEdgeLabels("month", "2026-12-01", "2026-12-09", "2026-12-09", "Vandaag")).toEqual({
      start: "1 dec",
      end: "Vandaag, 9 dec",
    });
    expect(chartEdgeLabels("month", "2026-10-01", "2026-10-31", "2026-12-09", "Vandaag")).toEqual({
      start: "1 okt",
      end: "31 okt",
    });
    expect(chartEdgeLabels("year", "2025-01-01", "2025-12-31", "2026-12-09", "Vandaag")).toEqual({
      start: "jan 2025",
      end: "dec 2025",
    });
    expect(chartEdgeLabels("all", "2023-01-04", "2026-12-09", "2026-12-09", "Vandaag").end).toBe("Vandaag");
  });
  it("labels custom ranges with full dates", () => {
    expect(chartEdgeLabels("custom", "2026-10-03", "2026-10-20", "2026-12-09", "Vandaag")).toEqual({
      start: "3 okt 2026",
      end: "20 okt 2026",
    });
  });
  it("counts the days left in the budget month", () => {
    expect(budgetDaysLeft("2026-12", "2026-12-09")).toBe(22);
    expect(budgetDaysLeft("2026-11", "2026-12-09")).toBeNull();
  });
  it("caps the spent share between 0 and 100", () => {
    expect(spentPercent(50, 200)).toBe(25);
    expect(spentPercent(500, 200)).toBe(100);
    expect(spentPercent(-5, 200)).toBe(0);
    expect(spentPercent(10, 0)).toBe(100);
  });
  it("eases from 0 to 1", () => {
    expect(easeBack(0)).toBeCloseTo(0);
    expect(easeBack(1)).toBe(1);
    expect(easeCubic(0)).toBe(0);
    expect(easeCubic(1)).toBe(1);
  });
});
