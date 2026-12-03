import { describe, expect, it } from "bun:test";
import { invoiceHref } from "./invoice-utils";

describe("invoiceHref", () => {
  it("opens drafts in the editor and every other status on the detail page", () => {
    expect(invoiceHref({ id: 7, status: "draft" })).toBe("/cashflow/invoices/new?edit=7");
    expect(invoiceHref({ id: 7, status: "sent" })).toBe("/cashflow/invoices/7");
    expect(invoiceHref({ id: 7, status: "paid" })).toBe("/cashflow/invoices/7");
    expect(invoiceHref({ id: 7, status: "overdue" })).toBe("/cashflow/invoices/7");
  });
});
