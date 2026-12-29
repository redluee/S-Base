import type { CashflowInvoiceSummary } from "@/lib/api";
import { openInvoices } from "../invoices/invoice-utils";

type Invoice = Pick<CashflowInvoiceSummary, "id" | "status" | "paymentDueDate">;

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
