import { describe, expect, it, beforeEach } from "bun:test";
import { setupTestDb } from "../../test-utils";
import { type AppError, ConflictError, NotFoundError, ValidationError } from "../../utils/errors";
import { CashflowInvoiceEmail, type MailSender } from "./cashflow-invoice-email";
import { CashflowService } from "./index";

function expectError(fn: () => unknown, type: new (...args: never[]) => AppError, key: string) {
  try {
    fn();
  } catch (error) {
    expect(error).toBeInstanceOf(type);
    expect((error as AppError).key).toBe(key);
    return;
  }
  throw new Error("expected function to throw");
}

describe("CashflowService", () => {
  let cashflow: CashflowService;
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    testerId = ids.testerId;
    cashflow = new CashflowService();
  });

  it("manages trade names CRUD", () => {
    expectError(
      () => cashflow.tradeNames.create(adminId, { displayName: "" }),
      ValidationError,
      "cashflow.displayNameRequired",
    );

    const tradeName = cashflow.tradeNames.create(adminId, {
      displayName: "Acme Corp",
      address: "Main Street 1",
      iban: "NL99BANK0123456789",
    });
    expect(tradeName.id).toBeDefined();
    expect(tradeName.displayName).toBe("Acme Corp");

    const list = cashflow.tradeNames.list(adminId);
    expect(list.some((t) => t.id === tradeName.id)).toBe(true);

    const fetched = cashflow.tradeNames.getById(adminId, tradeName.id);
    expect(fetched?.displayName).toBe("Acme Corp");

    const updated = cashflow.tradeNames.update(adminId, tradeName.id, { displayName: "Acme Group" });
    expect(updated?.displayName).toBe("Acme Group");

    const res = cashflow.tradeNames.remove(adminId, tradeName.id);
    expect(res?.deleted).toBe(true);
    expectError(() => cashflow.tradeNames.getById(adminId, tradeName.id), NotFoundError, "cashflow.tradeNameNotFound");
  });

  it("manages clients CRUD", () => {
    expectError(() => cashflow.clients.create(adminId, { name: "" }), ValidationError, "cashflow.clientNameRequired");

    const client = cashflow.clients.create(adminId, {
      name: "Global Tech",
      email: "contact@globaltech.com",
      standardRate: 85,
      contractPdfPath: "/api/uploads/contract-123.pdf",
      contractPdfName: "Contract_2026.pdf",
    });
    expect(client.id).toBeDefined();
    expect(client.name).toBe("Global Tech");
    expect(client.contractPdfPath).toBe("/api/uploads/contract-123.pdf");
    expect(client.contractPdfName).toBe("Contract_2026.pdf");

    const fetched = cashflow.clients.getById(adminId, client.id);
    expect(fetched?.email).toBe("contact@globaltech.com");
    expect(fetched?.contractPdfPath).toBe("/api/uploads/contract-123.pdf");
    expect(fetched?.contractPdfName).toBe("Contract_2026.pdf");

    const updated = cashflow.clients.update(adminId, client.id, {
      name: "Global Tech BV",
      standardRate: 90,
      contractPdfPath: "/api/uploads/contract-456.pdf",
      contractPdfName: "Updated_Contract.pdf",
    });
    expect(updated?.name).toBe("Global Tech BV");
    expect(updated?.standardRate).toBe(90);
    expect(updated?.contractPdfPath).toBe("/api/uploads/contract-456.pdf");
    expect(updated?.contractPdfName).toBe("Updated_Contract.pdf");

    const list = cashflow.clients.list(adminId);
    expect(list.some((c) => c.id === client.id)).toBe(true);

    const removeRes = cashflow.clients.remove(adminId, client.id);
    expect(removeRes?.deleted).toBe(true);
  });

  it("manages projects CRUD", () => {
    const client = cashflow.clients.create(adminId, { name: "Project Client" });
    const project = cashflow.projects.create(adminId, {
      clientId: client.id,
      name: "Website Redesign",
      location: "Amsterdam",
    });

    expect(project.id).toBeDefined();
    expect(project.name).toBe("Website Redesign");

    const fetched = cashflow.projects.getById(adminId, project.id);
    expect(fetched?.name).toBe("Website Redesign");
    expect(fetched?.clientName).toBe("Project Client");

    const updated = cashflow.projects.update(adminId, project.id, { name: "Website & App Redesign" });
    expect(updated?.name).toBe("Website & App Redesign");

    const list = cashflow.projects.list(adminId, client.id);
    expect(list.length).toBeGreaterThan(0);

    const removeRes = cashflow.projects.remove(adminId, project.id, false);
    expect(removeRes?.deleted).toBe(true);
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

  it("keeps every record private to its owner", () => {
    const tradeName = cashflow.tradeNames.create(adminId, { displayName: "Private Trade" });
    const client = cashflow.clients.create(adminId, { name: "Private Client" });
    const project = cashflow.projects.create(adminId, { clientId: client.id, name: "Private Project" });
    const invoice = cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: "2033-001" });
    const expense = cashflow.expenses.create(adminId, { description: "Private", amount: 1 });

    expectError(() => cashflow.tradeNames.getById(testerId, tradeName.id), NotFoundError, "cashflow.tradeNameNotFound");
    expectError(() => cashflow.clients.remove(testerId, client.id), NotFoundError, "cashflow.clientNotFound");
    expectError(() => cashflow.projects.getById(testerId, project.id), NotFoundError, "cashflow.projectNotFound");
    expectError(() => cashflow.invoices.getById(testerId, invoice.id), NotFoundError, "cashflow.invoiceNotFound");
    expectError(() => cashflow.invoices.markAsPaid(testerId, invoice.id), NotFoundError, "cashflow.invoiceNotFound");
    expectError(
      () => cashflow.expenses.update(testerId, expense.id, { notes: "x" }),
      NotFoundError,
      "cashflow.expenseNotFound",
    );
    expectError(
      () => cashflow.invoiceWrites.create(testerId, { clientId: client.id, invoiceNumber: "2033-002" }),
      NotFoundError,
      "cashflow.clientNotFound",
    );
    expectError(
      () => cashflow.projects.create(testerId, { clientId: client.id, name: "Stolen" }),
      NotFoundError,
      "cashflow.clientNotFound",
    );
    expectError(
      () => cashflow.expenses.create(testerId, { description: "x", amount: 1, tradeNameId: tradeName.id }),
      NotFoundError,
      "cashflow.tradeNameNotFound",
    );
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

  it("throws NotFoundError with a key for missing records instead of returning null", () => {
    expectError(
      () => cashflow.tradeNames.update(adminId, 999999, { displayName: "X" }),
      NotFoundError,
      "cashflow.tradeNameNotFound",
    );
    expectError(() => cashflow.tradeNames.remove(adminId, 999999), NotFoundError, "cashflow.tradeNameNotFound");
    expectError(() => cashflow.clients.getById(adminId, 999999), NotFoundError, "cashflow.clientNotFound");
    expectError(
      () => cashflow.clients.update(adminId, 999999, { name: "X" }),
      NotFoundError,
      "cashflow.clientNotFound",
    );
    expectError(() => cashflow.clients.remove(adminId, 999999), NotFoundError, "cashflow.clientNotFound");
    expectError(() => cashflow.projects.getById(adminId, 999999), NotFoundError, "cashflow.projectNotFound");
    expectError(
      () => cashflow.projects.update(adminId, 999999, { name: "X" }),
      NotFoundError,
      "cashflow.projectNotFound",
    );
    expectError(() => cashflow.projects.remove(adminId, 999999, false), NotFoundError, "cashflow.projectNotFound");
    expectError(() => cashflow.invoices.getById(adminId, 999999), NotFoundError, "cashflow.invoiceNotFound");
    expectError(
      () => cashflow.invoiceWrites.update(adminId, 999999, { name: "X" }),
      NotFoundError,
      "cashflow.invoiceNotFound",
    );
    expectError(() => cashflow.invoices.markAsPaid(adminId, 999999), NotFoundError, "cashflow.invoiceNotFound");
    expectError(() => cashflow.invoices.remove(adminId, 999999), NotFoundError, "cashflow.invoiceNotFound");
    expectError(
      () => cashflow.expenses.update(adminId, 999999, { notes: "X" }),
      NotFoundError,
      "cashflow.expenseNotFound",
    );
    expectError(() => cashflow.expenses.remove(adminId, 999999), NotFoundError, "cashflow.expenseNotFound");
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

  it("validates invoice email input before sending", async () => {
    const client = cashflow.clients.create(adminId, { name: "Mail Client" });
    const invoice = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-600", clientId: client.id });
    const full = { to: "a@example.test", subject: "S", message: "M", pdfBase64: "AAAA" };
    const cases: [Partial<typeof full>, string][] = [
      [{ to: " " }, "cashflow.emailRecipientRequired"],
      [{ subject: "" }, "cashflow.emailSubjectRequired"],
      [{ message: " " }, "cashflow.emailMessageRequired"],
      [{ pdfBase64: "" }, "cashflow.emailAttachmentMissing"],
    ];
    for (const [override, key] of cases) {
      await expect(cashflow.invoiceEmail.send(adminId, invoice.id, { ...full, ...override })).rejects.toMatchObject({
        key,
      });
    }
    await expect(cashflow.invoiceEmail.send(adminId, 999999, full)).rejects.toMatchObject({
      key: "cashflow.invoiceNotFound",
    });
  });

  it("stores a payment term per client, defaulting to 14 days", () => {
    const standard = cashflow.clients.create(adminId, { name: "Standard Term" });
    expect(standard.paymentTermDays).toBe(14);
    const custom = cashflow.clients.create(adminId, { name: "Custom Term", paymentTermDays: 30 });
    expect(custom.paymentTermDays).toBe(30);
    expect(cashflow.clients.update(adminId, custom.id, { name: "Renamed" }).paymentTermDays).toBe(30);
    expect(cashflow.clients.update(adminId, custom.id, { paymentTermDays: 7 }).paymentTermDays).toBe(7);
    for (const paymentTermDays of [0, 366, 2.5]) {
      expectError(
        () => cashflow.clients.create(adminId, { name: "Bad Term", paymentTermDays }),
        ValidationError,
        "cashflow.paymentTermInvalid",
      );
      expectError(
        () => cashflow.clients.update(adminId, custom.id, { paymentTermDays }),
        ValidationError,
        "cashflow.paymentTermInvalid",
      );
    }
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

  it("marks a draft invoice as sent once its email is sent, without downgrading paid invoices", async () => {
    const sent: string[] = [];
    const mailer: MailSender = async (options) => {
      sent.push(options.to);
    };
    const email = new CashflowInvoiceEmail(cashflow.invoices, cashflow.clients, mailer);
    const client = cashflow.clients.create(adminId, { name: "Mail Client", paymentTermDays: 21 });
    const full = { to: "a@example.test", subject: "S", message: "M", pdfBase64: "AAAA" };

    const draft = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-610", clientId: client.id });
    expect(draft.status).toBe("draft");
    const result = await email.send(adminId, draft.id, full);
    expect(result.sent).toBe(true);
    expect(result.invoice.status).toBe("sent");
    expect(result.invoice.dateCreated).not.toBeNull();
    expect(result.invoice.paymentDueDate).toBe((result.invoice.dateCreated ?? 0) + 21 * 86_400_000);
    expect(cashflow.invoices.getById(adminId, draft.id).status).toBe("sent");

    const paid = cashflow.invoiceWrites.create(adminId, {
      invoiceNumber: "2026-611",
      clientId: client.id,
      status: "paid",
      dateCreated: Date.now(),
    });
    expect((await email.send(adminId, paid.id, full)).invoice.status).toBe("paid");
    expect(sent).toEqual(["a@example.test", "a@example.test"]);

    const failing = new CashflowInvoiceEmail(cashflow.invoices, cashflow.clients, async () => {
      throw new Error("smtp down");
    });
    const other = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-612", clientId: client.id });
    await expect(failing.send(adminId, other.id, full)).rejects.toMatchObject({ key: "cashflow.emailSendFailed" });
    expect(cashflow.invoices.getById(adminId, other.id).status).toBe("draft");
  });

  it("refuses to delete a client that still has invoices", () => {
    const client = cashflow.clients.create(adminId, { name: "Client with invoice" });
    const invoice = cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: "KEEP-1" });
    expectError(() => cashflow.clients.remove(adminId, client.id), ConflictError, "cashflow.clientHasInvoices");
    expect(cashflow.invoices.getById(adminId, invoice.id).invoiceNumber).toBe("KEEP-1");
    cashflow.invoices.remove(adminId, invoice.id);
    expect(cashflow.clients.remove(adminId, client.id)).toEqual({ deleted: true });
  });

  it("keeps the agreed due date when an edit does not change the client or the invoice date", () => {
    const client = cashflow.clients.create(adminId, { name: "Terms", paymentTermDays: 14 });
    const dateCreated = Date.UTC(2026, 2, 1);
    const { id, paymentDueDate } = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      invoiceNumber: "DUE-1",
      dateCreated,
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
