import { eq } from "drizzle-orm";
import db from "../../db/client";
import { cashflowInvoices } from "../../db/schema";
import { sendMail } from "../../lib/mailer";
import { computeInvoiceStatus, computePaymentDueDate, invoicePdfFilename } from "../../shared/cashflow";
import { today } from "../../shared/dates";
import { AppError, ValidationError } from "../../utils/errors";
import type { CashflowClients } from "./cashflow-clients";
import type { CashflowInvoices } from "./cashflow-invoices";
import type { InvoiceEmailInput } from "./cashflow-types";

export type MailSender = typeof sendMail;

export class CashflowInvoiceEmail {
  constructor(
    private readonly invoices: CashflowInvoices,
    private readonly clients: CashflowClients,
    private readonly mailer: MailSender = sendMail,
  ) {}

  async send(userId: number, id: number, data: InvoiceEmailInput) {
    const invoice = this.invoices.requireOwned(userId, id);
    const to = data.to.trim();
    const subject = data.subject.trim();
    if (!to) throw new ValidationError("cashflow.emailRecipientRequired");
    if (!subject) throw new ValidationError("cashflow.emailSubjectRequired");
    if (!data.message.trim()) throw new ValidationError("cashflow.emailMessageRequired");
    if (!data.pdfBase64) throw new ValidationError("cashflow.emailAttachmentMissing");

    try {
      await this.mailer({
        to,
        subject,
        text: data.message,
        attachments: [
          {
            filename: invoicePdfFilename(invoice.invoiceNumber),
            content: Buffer.from(data.pdfBase64, "base64"),
            contentType: "application/pdf",
          },
        ],
      });
    } catch (error) {
      if (error instanceof AppError) throw error;
      console.error(JSON.stringify({ level: "error", code: "CASHFLOW_EMAIL", message: String(error) }));
      throw new AppError(502, "cashflow.emailSendFailed");
    }

    const now = Date.now();
    const status = computeInvoiceStatus(invoice.status, invoice.paymentDueDate, invoice.dateCreated, now);
    db.update(cashflowInvoices)
      .set(status === "overdue" ? { remindedAt: now } : { mailedAt: now })
      .where(eq(cashflowInvoices.id, id))
      .run();
    if (status === "draft") this.markSent(userId, invoice);
    return { sent: true, invoice: this.invoices.getById(userId, id) };
  }

  private markSent(userId: number, invoice: typeof cashflowInvoices.$inferSelect) {
    const dateCreated = invoice.dateCreated ?? Date.parse(`${today()}T00:00:00Z`);
    const paymentDueDate =
      invoice.paymentDueDate ??
      computePaymentDueDate(dateCreated, this.clients.getById(userId, invoice.clientId).paymentTermDays);
    db.update(cashflowInvoices)
      .set({ status: "sent", dateCreated, paymentDueDate })
      .where(eq(cashflowInvoices.id, invoice.id))
      .run();
  }
}
