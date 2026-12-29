import { beforeEach, describe, expect, it } from "bun:test";
import { expectError, setupTestDb } from "../../test-utils";
import { ConflictError, NotFoundError, ValidationError } from "../../utils/errors";
import { CashflowService } from "./index";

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

  it("refuses to delete a client that still has invoices", () => {
    const client = cashflow.clients.create(adminId, { name: "Client with invoice" });
    const invoice = cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: "KEEP-1" });
    expectError(() => cashflow.clients.remove(adminId, client.id), ConflictError, "cashflow.clientHasInvoices");
    expect(cashflow.invoices.getById(adminId, invoice.id).invoiceNumber).toBe("KEEP-1");
    cashflow.invoices.remove(adminId, invoice.id);
    expect(cashflow.clients.remove(adminId, client.id)).toEqual({ deleted: true });
  });

  it("counts the invoices and projects of a client, so deleting one can say what goes with it", () => {
    const client = cashflow.clients.create(adminId, { name: "Counted Client" });
    const other = cashflow.clients.create(adminId, { name: "Empty Client" });
    expect(client).toMatchObject({ invoiceCount: 0, projectCount: 0 });

    const project = cashflow.projects.create(adminId, { clientId: client.id, name: "Counted Project" });
    cashflow.invoiceWrites.create(adminId, { clientId: client.id, projectId: project.id, invoiceNumber: "C-1" });
    cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: "C-2" });

    const listed = cashflow.clients.list(adminId);
    expect(listed.find((c) => c.id === client.id)).toMatchObject({ invoiceCount: 2, projectCount: 1 });
    expect(listed.find((c) => c.id === other.id)).toMatchObject({ invoiceCount: 0, projectCount: 0 });
    expect(cashflow.clients.update(adminId, client.id, { name: "Renamed" })).toMatchObject({
      name: "Renamed",
      invoiceCount: 2,
    });
  });

  it("adds up what a client still has to pay, and how much of that is late", () => {
    const client = cashflow.clients.create(adminId, { name: "Paying Client", paymentTermDays: 14 });
    expect(client).toMatchObject({ totalOpen: 0, totalOverdue: 0 });
    const day = 24 * 60 * 60 * 1000;
    const bill = (invoiceNumber: string, status: "draft" | "sent" | "paid", daysAgo: number, unitPrice: number) =>
      cashflow.invoiceWrites.create(adminId, {
        clientId: client.id,
        invoiceNumber,
        status,
        dateCreated: Date.now() - daysAgo * day,
        lines: [{ taskDescription: "Work", quantity: 1, unitPrice, type: "hours" }],
      });
    bill("P-1", "draft", 60, 1);
    bill("P-2", "paid", 60, 10);
    bill("P-3", "sent", 0, 100);
    const late = bill("P-4", "sent", 60, 1000);
    const dueToday = bill("P-5", "sent", 14, 10000);

    expect(cashflow.invoices.getById(adminId, late.id).status).toBe("overdue");
    expect(cashflow.invoices.getById(adminId, dueToday.id).status).toBe("sent");
    const listed = cashflow.clients.list(adminId).find((c) => c.id === client.id);
    expect(listed).toMatchObject({ totalOpen: 11100, totalOverdue: 1000 });
  });

  it("adds up what is late on a project, without what is only open or paid", () => {
    const client = cashflow.clients.create(adminId, { name: "Late Client", paymentTermDays: 14 });
    const project = cashflow.projects.create(adminId, { clientId: client.id, name: "Late Project" });
    const day = 24 * 60 * 60 * 1000;
    const bill = (invoiceNumber: string, status: "sent" | "paid", daysAgo: number, unitPrice: number) =>
      cashflow.invoiceWrites.create(adminId, {
        clientId: client.id,
        projectId: project.id,
        invoiceNumber,
        status,
        dateCreated: Date.now() - daysAgo * day,
        lines: [{ taskDescription: "Work", quantity: 1, unitPrice, type: "hours" }],
      });
    bill("L-1", "paid", 60, 10);
    bill("L-2", "sent", 0, 100);
    bill("L-3", "sent", 60, 1000);
    const listed = cashflow.projects.list(adminId).find((p) => p.id === project.id);
    expect(listed).toMatchObject({ totalBilled: 10, totalOpen: 1100, totalOverdue: 1000 });
  });

  it("lists clients by name, whatever their capitals and accents", () => {
    for (const name of ["zebra", "Émile", "Fietsen", "adam"])
      cashflow.clients.create(testerId, { name: `Order ${name}` });
    const names = cashflow.clients
      .list(testerId)
      .map((client) => client.name)
      .filter((name) => name.startsWith("Order"));
    expect(names).toEqual(["Order adam", "Order Émile", "Order Fietsen", "Order zebra"]);
  });

  it("keeps a trade name that is the sender of an invoice, also through its project", () => {
    const own = cashflow.tradeNames.create(adminId, { displayName: "Own Sender" });
    const through = cashflow.tradeNames.create(adminId, { displayName: "Project Sender" });
    const unused = cashflow.tradeNames.create(adminId, { displayName: "Unused Sender" });
    const client = cashflow.clients.create(adminId, { name: "Sender Client" });
    const project = cashflow.projects.create(adminId, {
      clientId: client.id,
      tradeNameId: through.id,
      name: "Sender Project",
    });
    const first = cashflow.invoiceWrites.create(adminId, {
      clientId: client.id,
      tradeNameId: own.id,
      invoiceNumber: "TN-1",
    });
    const second = cashflow.invoiceWrites.create(adminId, { projectId: project.id, invoiceNumber: "TN-2" });
    cashflow.invoiceWrites.update(adminId, second.id, { tradeNameId: null });

    const counts = new Map(cashflow.tradeNames.list(adminId).map((entry) => [entry.id, entry.invoiceCount]));
    expect([own, through, unused].map((entry) => counts.get(entry.id))).toEqual([1, 1, 0]);
    for (const used of [own, through]) {
      expectError(() => cashflow.tradeNames.remove(adminId, used.id), ConflictError, "cashflow.tradeNameHasInvoices");
    }
    expect(cashflow.invoices.getById(adminId, first.id).tradeNameDisplay).toBe("Own Sender");
    expect(cashflow.tradeNames.remove(adminId, unused.id)).toEqual({ deleted: true });
  });

  it("knows who sent the last invoice of a client", () => {
    const [first, second] = ["Older Sender", "Newer Sender"].map((displayName) =>
      cashflow.tradeNames.create(adminId, { displayName }),
    );
    const client = cashflow.clients.create(adminId, { name: "Repeat Client" });
    expect(client.lastTradeNameId).toBeNull();
    for (const [index, tradeName] of [first, second].entries()) {
      cashflow.invoiceWrites.create(adminId, {
        clientId: client.id,
        tradeNameId: tradeName.id,
        invoiceNumber: `LAST-${index}`,
      });
    }
    cashflow.invoiceWrites.create(adminId, { clientId: client.id, invoiceNumber: "LAST-NONE" });
    expect(cashflow.clients.getById(adminId, client.id).lastTradeNameId).toBe(second.id);
  });

  it("tells what of a project was paid and what is still open", () => {
    const client = cashflow.clients.create(adminId, { name: "Open Client" });
    const project = cashflow.projects.create(adminId, { clientId: client.id, name: "Open Project" });
    for (const [status, unitPrice] of [
      ["paid", 100],
      ["sent", 250],
      ["draft", 900],
    ] as const) {
      cashflow.invoiceWrites.create(adminId, {
        projectId: project.id,
        invoiceNumber: `OPEN-${status}`,
        status,
        lines: [{ taskDescription: "Work", quantity: 1, unitPrice, type: "service" }],
      });
    }
    expect(cashflow.projects.list(adminId).find((entry) => entry.id === project.id)).toMatchObject({
      totalBilled: 100,
      totalOpen: 250,
    });
  });

  it("answers a saved project the way the list shows it", () => {
    const tradeName = cashflow.tradeNames.create(adminId, { displayName: "Studio" });
    const client = cashflow.clients.create(adminId, { name: "First Client" });
    const next = cashflow.clients.create(adminId, { name: "Second Client" });
    const project = cashflow.projects.create(adminId, {
      clientId: client.id,
      tradeNameId: tradeName.id,
      name: "Listed",
    });
    expect(project).toMatchObject({ clientName: "First Client", tradeNameDisplay: "Studio", invoiceCount: 0 });
    expect(cashflow.projects.list(adminId, client.id)).toEqual([project]);

    const moved = cashflow.projects.update(adminId, project.id, { clientId: next.id });
    expect(moved).toMatchObject({ name: "Listed", clientName: "Second Client", totalBilled: 0 });
  });
});
