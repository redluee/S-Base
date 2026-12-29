import { isOpenInvoice } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate } from "../../cashflow-format";
import { getServicePeriod } from "../../cashflow-service-period";
import { describeLine, lineTitle, statusDetail, statusNote, statusWord, vatNote } from "../invoice-utils";

type Line = CashflowInvoiceFull["lines"][number];

const together = (...parts: (string | false)[]) => parts.filter(Boolean).join(" · ");

/** Whether the line under the amount already says when it has to be paid. */
export const isDueDateInView = (invoice: Pick<CashflowInvoiceFull, "status" | "paymentDueDate">) =>
  isOpenInvoice(invoice.status) && invoice.paymentDueDate !== null;

/** The one line under the amount: when it has to be paid and how long that still is, how late it is, or when it was paid. */
export function statusLine(
  invoice: Pick<CashflowInvoiceFull, "status" | "paymentDueDate" | "datePaid">,
  now = new Date(),
): string {
  if (invoice.status === "paid" && invoice.datePaid) return t("cashflow.paidOn", { date: formatDate(invoice.datePaid, "long") });
  if (!isDueDateInView(invoice)) return statusWord(invoice.status);
  const until = t("cashflow.payUntil", { date: formatDate(invoice.paymentDueDate, "long") });
  return together(until, invoice.status === "overdue" ? statusNote(invoice, now) : statusDetail(invoice, now));
}

/** What an invoice is about, next to the client: its project, or its subject when it has no project. */
export const aboutInvoice = ({ clientName, projectName, name }: Pick<CashflowInvoiceFull, "clientName" | "projectName" | "name">) =>
  together(clientName, projectName || name || "");

const yearOf = (timestamp: number) => today(new Date(timestamp)).slice(0, 4);

/** A line of the invoice in two short texts: what it is, and how much with the day it was done. */
export function lineText(line: Line, { dateCreated, vatTotal }: Pick<CashflowInvoiceFull, "dateCreated" | "vatTotal">): { title: string; meta: string; isMissing: boolean } {
  const amount = describeLine(line);
  const isPlainDiscount = line.type === "discount" && !line.taskDescription.trim();
  const title = isPlainDiscount ? amount : lineTitle(line);
  // The year is only said when it is another one than on the invoice.
  const isSameYear = line.date !== null && dateCreated !== null && yearOf(line.date) === yearOf(dateCreated);
  return {
    title: title || t("cashflow.descriptionMissing"),
    meta: together(!isPlainDiscount && amount, vatTotal !== 0 && vatNote(line), line.date !== null && formatDate(line.date, isSameYear ? "day" : "short")),
    isMissing: !title,
  };
}

/** "18 dec 2026" or "3 dec 2026 – 18 dec 2026"; empty while the lines do not tell. */
export function periodText(invoice: Pick<CashflowInvoiceFull, "dateService" | "lines">): string {
  const period = getServicePeriod(invoice);
  return period ? [...new Set([period.start, period.end])].map((day) => formatDate(day)).join(" – ") : "";
}
