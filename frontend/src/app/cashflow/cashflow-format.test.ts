import { describe, expect, it } from "bun:test";
import { amountText, formatDate, formatMonth, formatPrice, parseAmount } from "./cashflow-format";

describe("formatPrice", () => {
  it("shows cents, and what a price has beyond them", () => {
    expect([75, 0.23, 0.225].map((amount) => formatPrice(amount).replace(/\s/g, " "))).toEqual(["€ 75,00", "€ 0,23", "€ 0,225"]);
  });
});

describe("parseAmount", () => {
  it("reads a decimal comma and a decimal point", () => {
    expect(parseAmount("24,20")).toBe(24.2);
    expect(parseAmount("24.20")).toBe(24.2);
    expect(parseAmount("0,125")).toBe(0.125);
    expect(parseAmount("0.125")).toBe(0.125);
    expect(parseAmount(",5")).toBe(0.5);
  });

  it("reads thousands", () => {
    expect(parseAmount("1.234,56")).toBe(1234.56);
    expect(parseAmount("1,234.56")).toBe(1234.56);
    expect(parseAmount("1.250")).toBe(1250);
    expect(parseAmount("€ 1.250.000")).toBe(1250000);
  });

  it("accepts a number that is still being typed", () => {
    expect(parseAmount("24,")).toBe(24);
    expect(parseAmount("7")).toBe(7);
  });

  it("reads an amount below zero, for a credit line", () => {
    expect(parseAmount("-50")).toBe(-50);
    expect(parseAmount("\u2212 1.250,50")).toBe(-1250.5);
  });

  it("refuses text that is not an amount", () => {
    for (const text of ["", " ", "abc", "12a", "5-", "--5", "-", ",", "1,2,3", "1.2.3", "1,234,567", "1.234.56", "1,234,56"]) expect(parseAmount(text)).toBeNull();
  });
});

describe("amountText", () => {
  it("writes money with cents only when there are any, and quantities as they are", () => {
    expect(amountText(82.5)).toBe("82,50");
    expect(amountText(75)).toBe("75");
    expect(amountText(7.5, "quantity")).toBe("7,5");
    expect(amountText("")).toBe("");
    expect(amountText(null)).toBe("");
  });

  it("is read back as the same number", () => {
    for (const value of [0.23, 0.225, 82.5, 1234.56, 1234.567, 19, -50, -0.5]) expect(parseAmount(amountText(value))).toBe(value);
  });
});

describe("dates", () => {
  it("shows a calendar date on the day it was chosen", () => {
    expect(formatDate(Date.UTC(2026, 11, 5))).toBe("5 dec 2026");
    expect(formatDate(Date.UTC(2026, 11, 5), "long")).toBe("5 december 2026");
    expect(formatDate(null)).toBe("—");
    expect(formatMonth("2026-12")).toBe("december 2026");
  });
});
