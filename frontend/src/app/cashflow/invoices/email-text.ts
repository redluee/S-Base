import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";

type MailedInvoice = Pick<
  CashflowInvoiceFull,
  "clientName" | "invoiceNumber" | "projectName" | "name" | "total" | "paymentDueDate" | "tradeNameDisplay" | "status" | "mailedAt"
>;

/** What the client is asked to do, which is nothing once it was paid or when money comes back. */
function paymentText(invoice: MailedInvoice, date: string): string {
  if (invoice.total < 0) return t("cashflow.emailCredit", { total: formatEuro(-invoice.total) });
  if (invoice.status === "paid") return t("cashflow.emailPaid");
  return invoice.paymentDueDate && invoice.total > 0 ? t("cashflow.emailDueDate", { date }) : "";
}

/** The mail that is ready to be sent: the invoice, a new version of it, or a reminder once it is overdue. */
export function emailText(invoice: MailedInvoice): { subject: string; message: string } {
  const about = invoice.projectName || invoice.name;
  const date = formatDate(invoice.paymentDueDate, "long");
  const values = {
    client: invoice.clientName,
    number: invoice.invoiceNumber,
    forSubject: about ? t("cashflow.emailForSubject", { subject: about }) : "",
    total: formatEuro(invoice.total),
    date,
  };
  const closing = t("cashflow.emailClosing", { sender: invoice.tradeNameDisplay ?? "" });
  if (invoice.status === "overdue" && invoice.total > 0) {
    return { subject: t("cashflow.reminderSubject", values), message: t("cashflow.reminderIntro", values) + closing };
  }
  const isCredit = invoice.total < 0;
  const intro = t(isCredit ? "cashflow.emailCreditIntro" : "cashflow.emailIntro", values);
  const again = invoice.mailedAt !== null;
  return {
    subject: t(again ? "cashflow.emailSubjectAgain" : "cashflow.emailSubject", values),
    message: intro + (again ? t("cashflow.emailReplaces") : "") + paymentText(invoice, date) + closing,
  };
}
