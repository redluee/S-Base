import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";

type MailedInvoice = Pick<
  CashflowInvoiceFull,
  "clientName" | "invoiceNumber" | "projectName" | "name" | "total" | "paymentDueDate" | "tradeNameDisplay" | "status"
>;

/** The mail that is ready to be sent: the invoice itself, or a reminder once it is overdue. */
export function emailText(invoice: MailedInvoice): { subject: string; message: string } {
  const about = invoice.projectName || invoice.name;
  const values = {
    client: invoice.clientName,
    number: invoice.invoiceNumber,
    forSubject: about ? t("cashflow.emailForSubject", { subject: about }) : "",
    total: formatEuro(invoice.total),
    date: formatDate(invoice.paymentDueDate, "long"),
  };
  const closing = t("cashflow.emailClosing", { sender: invoice.tradeNameDisplay ?? "" });
  if (invoice.status === "overdue") {
    return { subject: t("cashflow.reminderSubject", values), message: t("cashflow.reminderIntro", values) + closing };
  }
  const due = invoice.paymentDueDate ? t("cashflow.emailDueDate", values) : "";
  return { subject: t("cashflow.emailSubject", values), message: t("cashflow.emailIntro", values) + due + closing };
}

/** One or more addresses, with a comma or semicolon in between. Null when one of them is no address. */
export function readRecipients(text: string): string | null {
  const addresses = text.split(/[,;]/).map((part) => part.trim()).filter(Boolean);
  const valid = addresses.length > 0 && addresses.every((address) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(address));
  return valid ? addresses.join(", ") : null;
}
