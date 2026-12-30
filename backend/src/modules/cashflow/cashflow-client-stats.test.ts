import { beforeEach, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { cashflowInvoices } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import type { InvoiceInput } from "./cashflow-types";
import { CashflowService } from "./index";

const day = (date: string) => Date.parse(`${date}T12:00:00Z`);

describe("client stats", () => {
  let cashflow: CashflowService;
  let userId: number;
  let clientId: number;
  let count = 0;

  const create = (net: number, input: Partial<InvoiceInput>) => {
    count += 1;
    return cashflow.invoiceWrites.create(userId, {
      clientId,
      invoiceNumber: `C-${count}`,
      isKor: true,
      lines: [{ taskDescription: "Werk", type: "service", unitPrice: net, vatRate: 21 }],
      ...input,
    });
  };
  const stats = () => cashflow.clients.getById(userId, clientId).stats;

  beforeEach(async () => {
    userId = (await setupTestDb()).adminId;
    cashflow = new CashflowService();
    db.delete(cashflowInvoices).run();
    clientId = cashflow.clients.create(userId, { name: "Bakkerij Voorbeeld" }).id;
  });

  it("has nothing to say about a client without invoices", () => {
    expect(stats()).toEqual({
      income: 0,
      chargedCount: 0,
      paidCount: 0,
      averageInvoice: null,
      daysToPay: null,
      lastInvoiceAt: null,
      years: [],
    });
  });

  it("adds up what was paid without btw, and how long that took", () => {
    create(100, {
      status: "paid",
      dateCreated: day("2026-01-01"),
      datePaid: day("2026-01-11"),
      isKor: false,
    });
    create(200, { status: "paid", dateCreated: day("2026-02-01"), datePaid: day("2026-02-21") });
    create(300, { status: "sent", dateCreated: day("2026-03-01") });
    expect(stats()).toMatchObject({
      income: 300,
      chargedCount: 3,
      paidCount: 2,
      averageInvoice: 200,
      daysToPay: 15,
      lastInvoiceAt: day("2026-03-01"),
    });
  });

  it("divides it over the years, with drafts as planned and paid in the year of the payment", () => {
    create(100, { status: "paid", dateCreated: day("2025-12-20"), datePaid: day("2026-01-10") });
    create(50, { status: "sent", dateCreated: day("2026-05-01") });
    create(400, { status: "draft", dateCreated: day("2027-01-15") });
    expect(stats().years).toEqual([
      { year: 2026, paid: 100, open: 50, planned: 0 },
      { year: 2027, paid: 0, open: 0, planned: 400 },
    ]);
    expect(stats().lastInvoiceAt).toBe(day("2026-05-01"));
  });

  it("lists the clients that matter most first", () => {
    create(100, { status: "sent", dateCreated: day("2026-05-01") });
    const busy = cashflow.clients.create(userId, { name: "Zeilmakerij Voorbeeld" }).id;
    for (const net of [500, 600, 700]) {
      create(net, { clientId: busy, status: "paid", dateCreated: day("2026-05-01"), datePaid: day("2026-05-10") });
    }
    const names = cashflow.clients.list(userId).map(({ name }) => name);
    expect(names.slice(0, 2)).toEqual(["Zeilmakerij Voorbeeld", "Bakkerij Voorbeeld"]);
  });
});
