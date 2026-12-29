import type { CashflowInvoiceSummary } from "@/lib/api";
import { openInvoices, yearOf } from "../invoices/invoice-utils";

type Invoice = Pick<CashflowInvoiceSummary, "id" | "status" | "paymentDueDate">;

/** The drafts with a date in this year, the first one first. */
export function plannedIn<T extends Pick<CashflowInvoiceSummary, "id" | "status" | "dateCreated" | "dateService">>(invoices: T[], year: number): T[] {
  const momentOf = ({ dateCreated, dateService }: T) => dateCreated ?? dateService ?? 0;
  return invoices
    .filter((invoice) => invoice.status === "draft" && momentOf(invoice) !== 0 && yearOf(momentOf(invoice)) === year)
    .sort((a, b) => momentOf(a) - momentOf(b) || a.id - b.id);
}

/** What still has to come in, whatever year it is from, and what still has to be sent. */
export function receivables<T extends Invoice>(invoices: T[]) {
  const drafts = invoices.filter(({ status }) => status === "draft").length;
  return {
    /** The longest overdue first. */
    open: openInvoices(invoices),
    overdue: invoices.filter(({ status }) => status === "overdue").length,
    drafts,
    nothingSent: drafts === invoices.length,
  };
}
