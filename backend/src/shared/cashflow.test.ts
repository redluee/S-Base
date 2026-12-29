import { describe, expect, it } from "bun:test";
import {
  computeInvoiceStatus,
  computePaymentDueDate,
  DEFAULT_PAYMENT_TERM_DAYS,
  hasNewerVersion,
  isValidPaymentTerm,
  KOR_LIMIT,
  korLevel,
  lineTotals,
  sumAmounts,
  type TaxedLine,
  vatGroups,
  vatTotal,
} from "./cashflow";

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

describe("computeInvoiceStatus", () => {
  const due = Date.parse("2026-01-15T00:00:00Z");
  const statusAt = (now: string) =>
    computeInvoiceStatus("sent", due, Date.parse("2026-01-01T00:00:00Z"), Date.parse(now));

  it("calls an invoice overdue from the day after its due date", () => {
    expect(statusAt("2026-01-15T08:00:00Z")).toBe("sent");
    expect(statusAt("2026-01-15T22:59:00Z")).toBe("sent");
    expect(statusAt("2026-01-15T23:01:00Z")).toBe("overdue");
    expect(statusAt("2026-01-16T08:00:00Z")).toBe("overdue");
  });

  it("leaves drafts and paid invoices as they are", () => {
    const later = Date.parse("2026-02-01T00:00:00Z");
    expect(computeInvoiceStatus("draft", due, null, later)).toBe("draft");
    expect(computeInvoiceStatus("paid", due, null, later)).toBe("paid");
  });
});

describe("sumAmounts", () => {
  it("never answers minus zero for a discount that takes everything off", () => {
    const amounts = lineTotals([
      { type: "service", unitPrice: 83.2 },
      { type: "service", unitPrice: 270.76 },
      { type: "service", unitPrice: 155.1 },
      { type: "discount", discountType: "percentage", discountValue: 100 },
    ]);
    expect(Object.is(sumAmounts(amounts), 0)).toBe(true);
  });
});

describe("hasNewerVersion", () => {
  const invoice = { mailedAt: null, remindedAt: null, changedAt: null };

  it("is true once an invoice changed after the last mail", () => {
    expect(hasNewerVersion({ ...invoice, mailedAt: 10, changedAt: 20 })).toBe(true);
    expect(hasNewerVersion({ ...invoice, remindedAt: 10, changedAt: 20 })).toBe(true);
  });

  it("is false when nothing was mailed, nothing changed or the change was mailed too", () => {
    expect(hasNewerVersion({ ...invoice, changedAt: 20 })).toBe(false);
    expect(hasNewerVersion({ ...invoice, mailedAt: 10 })).toBe(false);
    expect(hasNewerVersion({ ...invoice, mailedAt: 10, remindedAt: 30, changedAt: 20 })).toBe(false);
  });
});

describe("vatGroups", () => {
  const line = (totalCost: number, vatRate: TaxedLine["vatRate"], type: TaxedLine["type"] = "service") => ({
    type,
    totalCost,
    vatRate,
  });

  it("calculates the btw per rate over the sum of its lines, not per line", () => {
    const lines = [line(0.1, 21), line(0.1, 21), line(0.1, 21), line(100, 9), line(50, 0)];
    expect(vatGroups(lines)).toEqual([
      { rate: 21, net: 0.3, vat: 0.06 },
      { rate: 9, net: 100, vat: 9 },
      { rate: 0, net: 50, vat: 0 },
    ]);
    expect(vatTotal(lines)).toBe(9.06);
  });

  it("names no rate that nothing was charged at", () => {
    expect(vatGroups([line(0, 21), line(100, 9)])).toEqual([{ rate: 9, net: 100, vat: 9 }]);
    expect(vatGroups([line(0, 21)])).toEqual([]);
  });

  it("leaves lines without btw out", () => {
    expect(vatGroups([line(1000, null), line(210, null)])).toEqual([]);
    expect(vatTotal([line(1000, null)])).toBe(0);
    expect(vatTotal([line(1000, null), line(100, 21)])).toBe(21);
  });

  it("spreads a discount over the rates by what is charged at each", () => {
    expect(vatGroups([line(300, 21), line(100, 9), line(-40, 21, "discount")])).toEqual([
      { rate: 21, net: 270, vat: 56.7 },
      { rate: 9, net: 90, vat: 8.1 },
    ]);
    expect(vatGroups([line(100, 21), line(100, null), line(-50, 21, "discount")])).toEqual([
      { rate: 21, net: 75, vat: 15.75 },
    ]);
  });

  it("loses no cent of a discount that can not be spread evenly", () => {
    const groups = vatGroups([line(10, 21), line(10, 9), line(10, 0), line(-10, 21, "discount")]);
    expect(sumAmounts(groups.map((group) => group.net))).toBe(20);
  });

  it("uses the rate of the discount when there is nothing to spread it over", () => {
    expect(vatGroups([line(-100, 21, "discount")])).toEqual([{ rate: 21, net: -100, vat: -21 }]);
    expect(vatGroups([line(-100, null, "discount")])).toEqual([]);
  });

  it("gives back on a credit invoice exactly what was charged", () => {
    expect(vatTotal([line(112.5, 21)])).toBe(23.63);
    expect(vatTotal([line(-112.5, 21)])).toBe(-23.63);
  });
});

describe("korLevel", () => {
  it("warns from four fifths of the limit, and is over it only above the limit itself", () => {
    expect([0, 15_999.99, 16_000, KOR_LIMIT, KOR_LIMIT + 0.01].map(korLevel)).toEqual([
      "ok",
      "ok",
      "near",
      "near",
      "over",
    ]);
  });
});
