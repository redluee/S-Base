import { beforeEach, describe, expect, it } from "bun:test";
import { setupTestDb } from "../../test-utils";
import { CashflowInvoiceEmail, type MailSender } from "./cashflow-invoice-email";
import { CashflowService } from "./index";

describe("cashflow invoice email", () => {
  let cashflow: CashflowService;
  let adminId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    cashflow = new CashflowService();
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

  it("remembers when an invoice was mailed and when a reminder went out", async () => {
    const email = new CashflowInvoiceEmail(cashflow.invoices, cashflow.clients, async () => {});
    const client = cashflow.clients.create(adminId, { name: "Mail Client", paymentTermDays: 14 });
    const full = { to: "a@example.test", subject: "S", message: "M", pdfBase64: "AAAA" };
    const listed = (id: number) => cashflow.invoices.list(adminId).find((invoice) => invoice.id === id);

    const draft = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-620", clientId: client.id });
    expect(draft).toMatchObject({ mailedAt: null, remindedAt: null });
    const before = Date.now();
    const { invoice } = await email.send(adminId, draft.id, full);
    expect(invoice.mailedAt).toBeGreaterThanOrEqual(before);
    expect(invoice.remindedAt).toBeNull();
    expect(listed(draft.id)).toMatchObject({ mailedAt: invoice.mailedAt, remindedAt: null });

    const late = cashflow.invoiceWrites.create(adminId, {
      invoiceNumber: "2026-621",
      clientId: client.id,
      status: "sent",
      dateCreated: Date.now() - 60 * 86_400_000,
      lines: [{ taskDescription: "Work", quantity: 1, unitPrice: 100, type: "service" }],
    });
    expect(late.status).toBe("overdue");
    const reminded = await email.send(adminId, late.id, full);
    expect(reminded.invoice.mailedAt).toBeNull();
    expect(reminded.invoice.remindedAt).toBeGreaterThanOrEqual(before);
    expect(listed(late.id)?.remindedAt).toBe(reminded.invoice.remindedAt);

    const failing = new CashflowInvoiceEmail(cashflow.invoices, cashflow.clients, async () => {
      throw new Error("smtp down");
    });
    const other = cashflow.invoiceWrites.create(adminId, { invoiceNumber: "2026-622", clientId: client.id });
    await expect(failing.send(adminId, other.id, full)).rejects.toMatchObject({ key: "cashflow.emailSendFailed" });
    expect(cashflow.invoices.getById(adminId, other.id).mailedAt).toBeNull();
  });
});
