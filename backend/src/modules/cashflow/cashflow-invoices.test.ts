import { beforeEach, describe, expect, it } from "bun:test";
import { expectError, setupTestDb } from "../../test-utils";
import { ConflictError, ValidationError } from "../../utils/errors";
import { CashflowService } from "./index";

describe("cashflow invoices", () => {
  let cashflow: CashflowService;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    testerId = ids.testerId;
    cashflow = new CashflowService();
  });

  it("numbers invoices numerically past 999 per user", () => {
    const client = cashflow.clients.create(testerId, { name: "Numbering Client" });
    expect(cashflow.invoices.nextNumber(testerId, 2031)).toBe("2031-001");
    for (const invoiceNumber of ["2031-999", "2031-1000"]) {
      cashflow.invoiceWrites.create(testerId, { clientId: client.id, invoiceNumber });
    }
    expect(cashflow.invoices.nextNumber(testerId, 2031)).toBe("2031-1001");
    expect(cashflow.invoices.nextNumber(adminId, 2031)).toBe("2031-001");
  });

  it("computes line totals on the server, including percentage and fixed discounts", () => {
    const client = cashflow.clients.create(adminId, { name: "Totals Client" });
    const invoice = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "2032-001",
      lines: [
        { taskDescription: "Work", quantity: 10, unitPrice: 80, type: "hours" },
        { taskDescription: "Trip", quantity: 0, unitPrice: 50, type: "travel_costs" },
        { taskDescription: "Loyalty", type: "discount", discountType: "percentage", discountValue: 10 },
        { taskDescription: "Voucher", type: "discount", discountType: "amount", discountValue: 25 },
      ],
    });
    expect(invoice.lines.map((l) => l.totalCost)).toEqual([800, 50, -85, -25]);
    expect(invoice.total).toBe(740);
  });

  it("reports the same status for an invoice in the list and in the dashboard totals", () => {
    const client = cashflow.clients.create(testerId, { name: "Status Client" });
    const invoice = cashflow.invoiceWrites.create(testerId, {
      clientId: client.id,
      invoiceNumber: "2034-001",
      status: "overdue",
      dateCreated: Date.now(),
      lines: [{ taskDescription: "Work", quantity: 1, unitPrice: 10, type: "hours" }],
    });
    const listed = cashflow.invoices.list(testerId).find((i) => i.id === invoice.id);
    const statuses = cashflow.dashboard.getStats(testerId).statusTotals.map((s) => s.status);
    expect(listed?.status).toBe("sent");
    expect(statuses).toContain("sent");
    expect(statuses).not.toContain("overdue");
  });

  it("manages invoices and invoice lines with status calculations", () => {
    const client = cashflow.clients.create(adminId, { name: "Invoice Client" });
    const invNum = cashflow.invoices.nextNumber(adminId, 2026);

    const lineDate = new Date("2026-03-15").getTime();
    const invoice = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: invNum,
      isKor: true,
      lines: [{ taskDescription: "Development", date: lineDate, quantity: 10, unitPrice: 80, type: "hours" }],
    });

    expect(invoice?.invoiceNumber).toBe(invNum);
    expect(invoice?.total).toBe(800);
    expect(invoice?.lines.length).toBe(1);
    expect(invoice?.lines[0].date).toBe(lineDate);

    expectError(
      () =>
        cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: invNum, isKor: true, lines: [] }),
      ConflictError,
      "cashflow.invoiceNumberInUse",
    );

    const paidInv = cashflow.invoices.markAsPaid(adminId, invoice!.id);
    expect(paidInv?.status).toBe("paid");
    expect(paidInv?.datePaid).toBeGreaterThan(0);

    const newLineDate = new Date("2026-03-20").getTime();
    const updated = cashflow.invoiceWrites.update(adminId, invoice!.id, {
      name: "Q3 Development Invoice",
      lines: [
        {
          taskDescription: "Development Part 2",
          date: newLineDate,
          quantity: 5,
          unitPrice: 80,
          type: "hours",
        },
      ],
    });
    expect(updated?.name).toBe("Q3 Development Invoice");
    expect(updated?.lines[0].date).toBe(newLineDate);
    expect(updated?.lines[0].taskDescription).toBe("Development Part 2");

    const delRes = cashflow.invoices.remove(adminId, invoice!.id);
    expect(delRes?.deleted).toBe(true);
  });

  it("lists invoices ordered by creation date (createdAt) descending including drafts", () => {
    const client = cashflow.clients.create(adminId, { name: "Sorting Client" });
    const inv1 = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "2026-010",
      dateCreated: new Date("2026-01-01").getTime(),
      lines: [{ taskDescription: "Task 1", quantity: 1, unitPrice: 100, type: "hours" }],
    });

    const inv2Draft = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "2026-011",
      dateCreated: null,
      lines: [{ taskDescription: "Draft Task", quantity: 1, unitPrice: 100, type: "hours" }],
    });

    const invoices = cashflow.invoices.list(adminId, undefined, undefined, client.id);
    expect(invoices.length).toBe(2);
    expect(invoices[0].id).toBe(inv2Draft!.id);
    expect(invoices[1].id).toBe(inv1!.id);
  });

  it("validates invoice input with typed errors", () => {
    const client = cashflow.clients.create(adminId, { name: "Validation Client" });
    expectError(
      () => cashflow.invoiceWrites.create(adminId, { invoiceNumber: "  ", clientId: client.id }),
      ValidationError,
      "cashflow.invoiceNumberRequired",
    );
    expectError(
      () => cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-500" }),
      ValidationError,
      "cashflow.clientRequired",
    );
    expectError(
      () => cashflow.projects.create(adminId, { clientId: client.id, name: " " }),
      ValidationError,
      "cashflow.projectNameRequired",
    );

    const invoice = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-501", clientId: client.id });
    expectError(
      () => cashflow.invoiceWrites.update(adminId, invoice.id, { invoiceNumber: "" }),
      ValidationError,
      "cashflow.invoiceNumberRequired",
    );

    const other = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-502", clientId: client.id });
    expectError(
      () => cashflow.invoiceWrites.update(adminId, other.id, { invoiceNumber: "2026-501" }),
      ConflictError,
      "cashflow.invoiceNumberInUse",
    );
    expect(cashflow.invoiceWrites.update(adminId, other.id, { invoiceNumber: "2026-502" }).invoiceNumber).toBe(
      "2026-502",
    );
  });

  it("computes the payment due date from the invoice date and the client's payment term", () => {
    const DAY = 86_400_000;
    const monthly = cashflow.clients.create(adminId, { name: "Monthly", paymentTermDays: 30 });
    const weekly = cashflow.clients.create(adminId, { name: "Weekly", paymentTermDays: 7 });
    const invoiceDate = Date.parse("2026-03-01T00:00:00Z");

    const invoice = cashflow.invoiceWrites.create(adminId, {
      clientId: monthly.id,
      invoiceNumber: "2026-700",
      dateCreated: invoiceDate,
    });
    expect(invoice.paymentDueDate).toBe(invoiceDate + 30 * DAY);

    const undated = cashflow.invoiceWrites.create(adminId, { clientId: monthly.id, invoiceNumber: "2026-701" });
    expect(undated.paymentDueDate).toBeNull();

    const moved = cashflow.invoiceWrites.update(adminId, invoice.id, { dateCreated: invoiceDate + DAY });
    expect(moved.paymentDueDate).toBe(invoiceDate + 31 * DAY);

    const switched = cashflow.invoiceWrites.update(adminId, invoice.id, { clientId: weekly.id });
    expect(switched.paymentDueDate).toBe(invoiceDate + 8 * DAY);

    cashflow.clients.update(adminId, weekly.id, { paymentTermDays: 60 });
    expect(cashflow.invoiceWrites.update(adminId, invoice.id, { name: "Renamed" }).paymentDueDate).toBe(
      invoiceDate + 8 * DAY,
    );
  });

  it("lets a saved draft follow the current term of the client, as the form shows", () => {
    const client = cashflow.clients.create(adminId, { name: "Draft terms", paymentTermDays: 14 });
    const dateCreated = Date.UTC(2026, 10, 1);
    const draft = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "DUE-0",
      dateCreated,
    });
    cashflow.clients.update(adminId, client.id, { paymentTermDays: 30 });
    const edit = { clientId: client.id, dateCreated, status: "sent" as const };
    const sent = cashflow.invoiceWrites.update(adminId, draft.id, edit);
    expect(sent.paymentDueDate).toBe(dateCreated + 30 * 86_400_000);
  });

  it("keeps the agreed due date when an edit does not change the client or the invoice date", () => {
    const client = cashflow.clients.create(adminId, { name: "Terms", paymentTermDays: 14 });
    const dateCreated = Date.UTC(2026, 2, 1);
    const { id, paymentDueDate } = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "DUE-1",
      dateCreated,
      status: "sent",
    });
    cashflow.clients.update(adminId, client.id, { paymentTermDays: 30 });
    const edit = { clientId: client.id, dateCreated, name: "New name" };
    expect(cashflow.invoiceWrites.update(adminId, id, edit).paymentDueDate).toBe(paymentDueDate);
    const moved = cashflow.invoiceWrites.update(adminId, id, { ...edit, dateCreated: dateCreated + 86_400_000 });
    expect(moved.paymentDueDate).toBe(dateCreated + 31 * 86_400_000);
  });

  it("rounds every line to cents so the lines add up to the total", () => {
    const client = cashflow.clients.create(adminId, { name: "Rounding" });
    const trip = { type: "travel_costs" as const, taskDescription: "Trip", quantity: 12.5, unitPrice: 0.23 };
    const invoice = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "ROUND-1",
      lines: [
        trip,
        trip,
        trip,
        { type: "discount", taskDescription: "Discount", discountType: "percentage", discountValue: 5 },
      ],
    });
    expect(invoice.lines.map((line) => line.totalCost)).toEqual([2.88, 2.88, 2.88, -0.43]);
    expect(invoice.total).toBe(8.21);
  });
});
