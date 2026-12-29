import { hasNewerVersion } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";

type MailedInvoice = Pick<
  CashflowInvoiceFull,
  | "clientName"
  | "invoiceNumber"
  | "projectName"
  | "name"
  | "total"
  | "paymentDueDate"
  | "tradeNameDisplay"
  | "status"
  | "mailedAt"
  | "remindedAt"
  | "changedAt"
>;

/** What the client is asked to do, which is nothing once it was paid or when money comes back. */
function paymentText({ total, status, paymentDueDate }: MailedInvoice, now: Date): string {
  if (total < 0) return t("cashflow.emailCredit", { total: formatEuro(-total) });
  if (status === "paid") return t("cashflow.emailPaid");
  if (!paymentDueDate || total === 0) return "";
  const isPast = today(new Date(paymentDueDate)) < today(now);
  return t(isPast ? "cashflow.emailDueWas" : "cashflow.emailDueDate", { date: formatDate(paymentDueDate, "long") });
}

/** The mail that is ready to be sent: the invoice, or a reminder of it. Says so when it takes the place of an earlier version. */
export function emailText(invoice: MailedInvoice, reminder = false, now = new Date()): { subject: string; message: string } {
  const about = invoice.projectName || invoice.name;
  const values = {
    client: invoice.clientName,
    number: invoice.invoiceNumber,
    forSubject: about ? t("cashflow.emailForSubject", { subject: about }) : "",
    total: formatEuro(invoice.total),
    date: formatDate(invoice.paymentDueDate, "long"),
  };
  const isNewer = hasNewerVersion(invoice);
  const replaces = isNewer ? t("cashflow.emailReplaces") : "";
  const closing = t("cashflow.emailClosing", { sender: invoice.tradeNameDisplay ?? "" });
  if (reminder) {
    return { subject: t("cashflow.reminderSubject", values), message: t("cashflow.reminderIntro", values) + replaces + closing };
  }
  const intro = t(invoice.total < 0 ? "cashflow.emailCreditIntro" : "cashflow.emailIntro", values);
  return {
    subject: t(isNewer ? "cashflow.emailSubjectAgain" : "cashflow.emailSubject", values),
    message: intro + replaces + paymentText(invoice, now) + closing,
  };
}
