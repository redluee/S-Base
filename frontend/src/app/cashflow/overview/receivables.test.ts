import { describe, expect, it } from "bun:test";
import type { InvoiceStatus } from "@backend/shared/cashflow";
import { receivables } from "./receivables";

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
