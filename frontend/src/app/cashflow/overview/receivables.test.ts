import { describe, expect, it } from "bun:test";
import type { InvoiceStatus } from "@backend/shared/cashflow";
import { plannedIn, receivables } from "./receivables";

const invoices = (...list: [InvoiceStatus, number | null][]) =>
  list.map(([status, paymentDueDate], index) => ({ id: index + 1, status, paymentDueDate }));

describe("receivables", () => {
  it("puts the longest overdue first and counts what is late and what is not sent", () => {
    const { open, overdue, drafts, nothingSent } = receivables(
      invoices(["paid", 1], ["sent", 900], ["draft", null], ["overdue", 300], ["overdue", 200], ["draft", 5]),
    );
    expect(open.map(({ id }) => id)).toEqual([5, 4, 2]);
    expect({ overdue, drafts, nothingSent }).toEqual({ overdue: 2, drafts: 2, nothingSent: false });
  });

  it("tells drafts only from everything paid", () => {
    expect(receivables(invoices(["draft", null])).nothingSent).toBe(true);
    expect(receivables(invoices(["draft", null], ["paid", 1])).nothingSent).toBe(false);
  });
});

describe("plannedIn", () => {
  const draft = (id: number, dateCreated: number | null, dateService: number | null = null, status: InvoiceStatus = "draft") => ({ id, status, dateCreated, dateService });
  const day = (year: number, month: number) => new Date(year, month - 1, 15, 12).getTime();

  it("has the drafts of that year in the order of their dates", () => {
    const list = [draft(1, day(2027, 3)), draft(2, day(2027, 1)), draft(3, null, day(2027, 2)), draft(4, day(2026, 12)), draft(5, null), draft(6, day(2027, 1), null, "sent")];
    expect(plannedIn(list, 2027).map(({ id }) => id)).toEqual([2, 3, 1]);
  });
});
