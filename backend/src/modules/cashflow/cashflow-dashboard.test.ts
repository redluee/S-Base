import { beforeEach, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { cashflowExpenses, cashflowInvoices } from "../../db/schema";
import { expectError, setupTestDb } from "../../test-utils";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { CashflowService } from "./index";

describe("cashflow dashboard", () => {
  let cashflow: CashflowService;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    testerId = ids.testerId;
    cashflow = new CashflowService();
    db.delete(cashflowInvoices).run();
    db.delete(cashflowExpenses).run();
  });

  it("keeps draft status when dateCreated is filled and calculates expected income in dashboard stats", () => {
    const client = cashflow.clients.create(adminId, { name: "Draft Expected Client" });
    const draftDate = new Date("2026-10-15").getTime();

    const draftInv = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "2026-099",
      status: "draft",
      dateCreated: draftDate,
      lines: [{ taskDescription: "Future Project", quantity: 1, unitPrice: 1500, type: "hours" }],
    });

    expect(draftInv?.status).toBe("draft");

    const fetched = cashflow.invoices.getById(adminId, draftInv!.id);
    expect(fetched?.status).toBe("draft");

    const listed = cashflow.invoices.list(adminId, "draft");
    const found = listed.find((i) => i.id === draftInv!.id);
    expect(found).toBeDefined();
    expect(found?.status).toBe("draft");

    const stats = cashflow.dashboard.getStats(adminId, 2026);
    const octMonth = stats.monthlyIncome.find((m) => m.month === "2026-10");
    expect(octMonth).toBeDefined();
    expect(octMonth?.paid).toBe(0);
    expect(octMonth?.draft).toBe(1500);
    expect(octMonth?.expected).toBe(1500);
  });

  it("manages company expenses CRUD and integrates with dashboard stats", () => {
    const tradeName = cashflow.tradeNames.create(adminId, { displayName: "Design Studio" });

    expectError(
      () => cashflow.expenses.create(adminId, { description: "", amount: 100 }),
      ValidationError,
      "cashflow.expenseDescriptionRequired",
    );

    const expDate = new Date("2026-05-10").getTime();
    const exp1 = cashflow.expenses.create(adminId, {
      description: "Cloud Server Hosting",
      category: "Software & Abonnementen",
      amount: 85.5,
      date: expDate,
      tradeNameId: tradeName.id,
      receiptPdfPath: "/api/uploads/receipt-1.pdf",
      receiptPdfName: "invoice_server_may.pdf",
      notes: "Monthly VPS cost",
    });

    expect(exp1?.id).toBeDefined();
    expect(exp1?.description).toBe("Cloud Server Hosting");
    expect(exp1?.amount).toBe(85.5);
    expect(exp1?.tradeNameDisplay).toBe("Design Studio");
    expect(exp1?.receiptPdfPath).toBe("/api/uploads/receipt-1.pdf");

    const fetched = cashflow.expenses.getById(adminId, exp1!.id);
    expect(fetched?.description).toBe("Cloud Server Hosting");

    const updated = cashflow.expenses.update(adminId, exp1!.id, {
      amount: 95.0,
      description: "Cloud Server Hosting (Upgraded)",
    });
    expect(updated?.amount).toBe(95.0);
    expect(updated?.description).toBe("Cloud Server Hosting (Upgraded)");

    const list = cashflow.expenses.list(adminId, { year: 2026 });
    expect(list.some((e) => e.id === exp1!.id)).toBe(true);

    const filteredCategory = cashflow.expenses.list(adminId, { category: "Software & Abonnementen" });
    expect(filteredCategory.some((e) => e.id === exp1!.id)).toBe(true);

    const stats = cashflow.dashboard.getStats(adminId, 2026);
    expect(stats.totalExpenses12m).toBeGreaterThanOrEqual(95);
    const mayExp = stats.monthlyExpenses.find((m) => m.month === "2026-05");
    expect(mayExp?.total).toBe(95);

    const deleted = cashflow.expenses.remove(adminId, exp1!.id);
    expect(deleted?.deleted).toBe(true);
    expectError(() => cashflow.expenses.getById(adminId, exp1!.id), NotFoundError, "cashflow.expenseNotFound");
  });

  it("knows the latest year with figures, where a draft counts once it has a date", () => {
    const next = new Date().getFullYear() + 1;
    const lastYear = (year?: number) => cashflow.dashboard.getStats(testerId, year).lastRecordYear;
    expect(lastYear()).toBe(next - 1);
    const client = cashflow.clients.create(testerId, { name: "Voorbeeld BV" });
    const invoice = { clientId: client.id, dateCreated: new Date(next, 5, 1).getTime() };
    cashflow.invoiceWrites.create(testerId, { clientId: client.id, invoiceNumber: "N-0", status: "draft" });
    expect(lastYear()).toBe(next - 1);
    cashflow.invoiceWrites.create(testerId, { ...invoice, invoiceNumber: "N-1", status: "draft" });
    expect(lastYear()).toBe(next);
    const date = new Date(next + 1, 0, 1).getTime();
    cashflow.expenses.create(testerId, { description: "Hosting", amount: 10, date });
    expect(lastYear(next)).toBe(next + 1);
  });

  it("shows a draft for next year as planned in its month, also with only the day of the work", () => {
    const next = new Date().getFullYear() + 1;
    const client = cashflow.clients.create(testerId, { name: "Voorbeeld BV" });
    const lines = [{ taskDescription: "Werk", unitPrice: 300, type: "service" as const }];
    const january = new Date(next, 0, 15).getTime();
    cashflow.invoiceWrites.create(testerId, {
      clientId: client.id,
      invoiceNumber: "P-1",
      dateCreated: january,
      lines,
    });
    cashflow.invoiceWrites.create(testerId, {
      clientId: client.id,
      invoiceNumber: "P-2",
      dateService: january,
      lines,
    });
    const stats = cashflow.dashboard.getStats(testerId, next);
    expect(stats.monthlyIncome.map(({ month, paid, draft }) => ({ month, paid, draft }))).toEqual([
      { month: `${next}-01`, paid: 0, draft: 600 },
    ]);
    expect([stats.totalPlanned, stats.totalPaid12m]).toEqual([600, 0]);
  });

  it("counts only the drafts that are in the planned amount", () => {
    const client = cashflow.clients.create(testerId, { name: "Voorbeeld BV" });
    const lines = [{ taskDescription: "Werk", unitPrice: 300, type: "service" as const }];
    const draft = { clientId: client.id, status: "draft" as const, lines };
    cashflow.invoiceWrites.create(testerId, { ...draft, invoiceNumber: "P-1", dateCreated: Date.now() });
    cashflow.invoiceWrites.create(testerId, { ...draft, invoiceNumber: "P-2" });
    const { totalPlanned, plannedCount } = cashflow.dashboard.getStats(testerId);
    expect({ totalPlanned, plannedCount }).toEqual({ totalPlanned: 300, plannedCount: 1 });
  });

  it("computes firstRecordYear correctly based on the earliest invoice or expense record", () => {
    const client = cashflow.clients.create(testerId, { name: "Year Test Client" });

    const initialStats = cashflow.dashboard.getStats(testerId);
    expect(initialStats.firstRecordYear).toBe(new Date().getFullYear());

    const oldDate = new Date("2023-04-15").getTime();
    cashflow.invoiceWrites.create(testerId, {
      clientId: client.id,
      invoiceNumber: "2023-001",
      dateCreated: oldDate,
      lines: [{ taskDescription: "Historical Work", quantity: 1, unitPrice: 500, type: "hours" }],
    });

    const updatedStats = cashflow.dashboard.getStats(testerId);
    expect(updatedStats.firstRecordYear).toBe(2023);
  });

  it("counts open invoices of every year", () => {
    const user = testerId;
    const before = cashflow.dashboard.openInvoices(user);
    const client = cashflow.clients.create(user, { name: "Slow payer" });
    const day = 86_400_000;
    for (const [invoiceNumber, daysAgo] of [
      ["OPEN-1", 800],
      ["OPEN-2", 1],
    ] as const) {
      cashflow.invoiceWrites.create(user, {
        clientId: client.id,
        invoiceNumber,
        dateCreated: Date.now() - daysAgo * day,
        status: "sent",
        lines: [{ type: "hours", taskDescription: "Work", quantity: 1, unitPrice: 100 }],
      });
    }
    expect(cashflow.dashboard.getStats(user, new Date().getFullYear()).open).toEqual({
      total: before.total + 200,
      count: before.count + 2,
      overdueCount: before.overdueCount + 1,
    });
  });
});
