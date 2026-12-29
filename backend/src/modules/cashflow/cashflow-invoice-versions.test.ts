import { beforeEach, describe, expect, it } from "bun:test";
import { setupTestDb } from "../../test-utils";
import { CashflowInvoiceEmail } from "./cashflow-invoice-email";
import { CashflowService } from "./index";

const MAIL = { to: "a@example.test", subject: "S", message: "M", pdfBase64: "AAAA" };
const LINE = { taskDescription: "Work", quantity: 1, unitPrice: 100, type: "service" as const };
const DAY = 86_400_000;

describe("versions of a cashflow invoice", () => {
  let cashflow: CashflowService;
  let email: CashflowInvoiceEmail;
  let adminId: number;
  let clientId: number;

  beforeEach(async () => {
    adminId = (await setupTestDb()).adminId;
    cashflow = new CashflowService();
    email = new CashflowInvoiceEmail(cashflow.invoices, cashflow.clients, async () => {});
    clientId = cashflow.clients.create(adminId, { name: "Client" }).id;
  });

  const create = (invoiceNumber: string, over = {}) =>
    cashflow.invoiceWrites.create(adminId, {
      invoiceNumber,
      clientId,
      status: "sent",
      dateCreated: Date.now(),
      lines: [LINE],
      ...over,
    });

  const listed = (id: number) => cashflow.invoices.list(adminId).find((invoice) => invoice.id === id);

  it("remembers when what is on the invoice changed, not when only its status did", () => {
    const { id, dateCreated } = create("2026-8700");
    const changedAt = () => cashflow.invoices.getById(adminId, id).changedAt;
    expect(changedAt()).toBeNull();

    cashflow.invoiceWrites.update(adminId, id, { dateCreated, lines: [LINE], name: "Subject of the mail" });
    cashflow.invoiceWrites.update(adminId, id, { status: "paid", datePaid: Date.now() });
    cashflow.invoiceWrites.update(adminId, id, { status: "sent", datePaid: null });
    expect(changedAt()).toBeNull();

    const before = Date.now();
    cashflow.invoiceWrites.update(adminId, id, { lines: [{ ...LINE, unitPrice: 80 }] });
    expect(changedAt()).toBeGreaterThanOrEqual(before);
    expect(listed(id)?.changedAt).toBe(changedAt());
  });

  it("logs a corrected version of an overdue invoice as the invoice itself, not as a reminder", async () => {
    const late = create("2026-8710", { dateCreated: Date.now() - 60 * DAY });
    expect(late.status).toBe("overdue");
    const corrected = await email.send(adminId, late.id, { ...MAIL, reminder: false });
    expect(corrected.invoice.mailedAt).not.toBeNull();
    expect(corrected.invoice.remindedAt).toBeNull();
    const reminded = await email.send(adminId, late.id, { ...MAIL, reminder: true });
    expect(reminded.invoice.remindedAt).not.toBeNull();
  });

  it("keeps the sender of an invoice when the project it came from is deleted", () => {
    const tradeName = cashflow.tradeNames.create(adminId, { displayName: "Studio", iban: "NL00 BANK 0000 0000 00" });
    const project = cashflow.projects.create(adminId, { name: "Project", clientId });
    const { id } = create("2026-8720", { projectId: project.id });
    cashflow.projects.update(adminId, project.id, { tradeNameId: tradeName.id });
    expect(cashflow.invoices.getById(adminId, id).tradeNameDisplay).toBe("Studio");
    cashflow.projects.remove(adminId, project.id, false);
    expect(cashflow.invoices.getById(adminId, id)).toMatchObject({ projectId: null, tradeNameDisplay: "Studio" });
  });

  it("keeps a project with its client once there are invoices", () => {
    const other = cashflow.clients.create(adminId, { name: "Other" });
    const project = cashflow.projects.create(adminId, { name: "Project", clientId });
    expect(cashflow.projects.update(adminId, project.id, { clientId: other.id }).clientId).toBe(other.id);
    cashflow.projects.update(adminId, project.id, { clientId });
    create("2026-8730", { projectId: project.id });
    expect(cashflow.projects.update(adminId, project.id, { clientId, name: "Renamed" }).name).toBe("Renamed");
    expect(() => cashflow.projects.update(adminId, project.id, { clientId: other.id })).toThrow(
      expect.objectContaining({ key: "cashflow.projectClientFixed" }),
    );
  });

  it("lists what the lines are about, to search in", () => {
    const { id } = create("2026-8740", { lines: [LINE, { ...LINE, taskDescription: "Photos" }] });
    expect(listed(id)?.lineText).toBe("Work Photos");
    expect(listed(create("2026-8741", { lines: [] }).id)?.lineText).toBe("");
  });
});
