import { describe, expect, it } from "bun:test";
import {
  EMPTY_VALUE,
  MINUS,
  formatAbsMoney,
  formatAxisMoney,
  formatCount,
  formatDateRange,
  formatDayLabel,
  formatDayMonth,
  formatDayMonthYear,
  formatMoney,
  formatMonthLabel,
  formatMonthName,
  formatNumericDate,
  formatOutgoingMoney,
  formatShortMonthLabel,
  formatSignedMoney,
} from "./finance-format";

const plain = (text: string) => text.replace(/ /g, " ");

describe("Finance money formatting", () => {
  it("shows exact cents and never rounds to whole euros", () => {
    expect(plain(formatMoney(123456))).toBe("€ 1.234,56");
    expect(plain(formatMoney(1200))).toBe("€ 12,00");
    expect(plain(formatMoney(1))).toBe("€ 0,01");
    expect(plain(formatMoney(99999949))).toBe("€ 999.999,49");
    expect(plain(formatAbsMoney(-450))).toBe("€ 4,50");
  });
  it("keeps the sign of negative balances with a true minus", () => {
    expect(plain(formatMoney(-123456))).toBe(`${MINUS}€ 1.234,56`);
    expect(plain(formatMoney(-1))).toBe(`${MINUS}€ 0,01`);
    expect(plain(formatMoney(0))).toBe("€ 0,00");
    expect(formatMoney(-0)).toBe(formatMoney(0));
  });
  it("shows a placeholder for missing values", () => {
    expect(formatMoney(null)).toBe(EMPTY_VALUE);
    expect(formatMoney(undefined)).toBe(EMPTY_VALUE);
    expect(formatSignedMoney(null)).toBe(EMPTY_VALUE);
    expect(formatOutgoingMoney(null)).toBe(EMPTY_VALUE);
  });
  it("adds explicit signs to changes", () => {
    expect(plain(formatSignedMoney(1205))).toBe("+€ 12,05");
    expect(plain(formatSignedMoney(-350))).toBe(`${MINUS}€ 3,50`);
    expect(plain(formatSignedMoney(0))).toBe("€ 0,00");
    expect(plain(formatSignedMoney(0, { zero: "plus" }))).toBe("+€ 0,00");
  });
  it("marks outgoing amounts as negative whatever their stored sign", () => {
    expect(plain(formatOutgoingMoney(4599))).toBe(`${MINUS}€ 45,99`);
    expect(plain(formatOutgoingMoney(-4599))).toBe(`${MINUS}€ 45,99`);
    expect(plain(formatOutgoingMoney(0))).toBe("€ 0,00");
  });
  it("compacts axis ticks only", () => {
    expect(formatAxisMoney(85000)).toBe("€850");
    expect(formatAxisMoney(1240000)).toBe("€12,4k");
    expect(formatAxisMoney(-120000)).toBe(`${MINUS}€1,2k`);
    expect(formatAxisMoney(-20)).toBe("€0");
    expect(formatAxisMoney(0)).toBe("€0");
  });
  it("groups counts", () => {
    expect(formatCount(1234)).toBe("1.234");
    expect(formatCount(7)).toBe("7");
  });
});

describe("Finance date formatting", () => {
  it("formats calendar dates in Dutch without timezone shifts", () => {
    expect(formatDayLabel("2026-10-23")).toBe("vr 23 okt 2026");
    expect(formatDayMonth("2026-10-23")).toBe("23 okt");
    expect(formatDayMonthYear("2026-03-01")).toBe("1 mrt 2026");
    expect(formatNumericDate("2025-03-30")).toBe("30-03-2025");
    expect(formatNumericDate(null)).toBe(EMPTY_VALUE);
    expect(formatDayLabel(null)).toBe(EMPTY_VALUE);
  });
  it("formats months", () => {
    expect(formatMonthLabel("2026-12")).toBe("december 2026");
    expect(formatMonthLabel("2026-12-09")).toBe("december 2026");
    expect(formatShortMonthLabel("2023-01")).toBe("jan 2023");
    expect(formatMonthName("2026-05")).toBe("mei");
  });
  it("formats inclusive day ranges compactly", () => {
    expect(formatDateRange("2026-10-03", "2026-10-09")).toBe("3 – 9 okt 2026");
    expect(formatDateRange("2026-09-28", "2026-10-09")).toBe("28 sep – 9 okt 2026");
    expect(formatDateRange("2025-12-28", "2026-01-09")).toBe("28 dec 2025 – 9 jan 2026");
    expect(formatDateRange("2026-10-09", "2026-10-09")).toBe("9 okt 2026");
    expect(formatDateRange("", "2026-10-09")).toBe(EMPTY_VALUE);
  });
});
