import { describe, expect, it } from "bun:test";
import { computePaymentDueDate, DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm } from "./cashflow";

describe("computePaymentDueDate", () => {
  it("adds the payment term in days to the invoice date", () => {
    const invoiceDate = Date.parse("2026-03-01T00:00:00Z");
    expect(computePaymentDueDate(invoiceDate, DEFAULT_PAYMENT_TERM_DAYS)).toBe(Date.parse("2026-03-15T00:00:00Z"));
    expect(computePaymentDueDate(invoiceDate, 30)).toBe(Date.parse("2026-03-31T00:00:00Z"));
  });

  it("crosses month, year and daylight saving boundaries on calendar days", () => {
    expect(computePaymentDueDate(Date.parse("2026-12-20T00:00:00Z"), 14)).toBe(Date.parse("2027-01-03T00:00:00Z"));
    expect(computePaymentDueDate(Date.parse("2026-03-20T00:00:00Z"), 14)).toBe(Date.parse("2026-04-03T00:00:00Z"));
  });

  it("has no due date without an invoice date", () => {
    expect(computePaymentDueDate(null, 14)).toBeNull();
    expect(computePaymentDueDate(undefined, 14)).toBeNull();
  });
});

describe("isValidPaymentTerm", () => {
  it("accepts whole days from 1 to 365", () => {
    expect([1, 14, 365].map(isValidPaymentTerm)).toEqual([true, true, true]);
    expect([0, -1, 366, 14.5, Number.NaN].map(isValidPaymentTerm)).toEqual([false, false, false, false, false]);
  });
});
