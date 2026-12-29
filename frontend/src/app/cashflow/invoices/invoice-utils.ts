import { type InvoiceStatus, isOpenInvoice } from "@backend/shared/cashflow";
import { daysBetween, parseDateString, today } from "@backend/shared/dates";
import type { CashflowInvoiceFull, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { amountText, formatCount, formatDate, formatEuro } from "../cashflow-format";
import { amountTexts, matchesSearch } from "../search";

export type SortField = "number" | "client" | "date" | "dueDate" | "total";
export type SortOrder = "asc" | "desc";

/** The groups an invoice list can be narrowed to. "open" is everything that still has to be paid. */
export const STATUS_FILTERS = ["", "open", "overdue", "draft", "paid"] as const;

export const INVOICE_FILTERS = {
  q: "",
  clientId: "",
  projectId: "",
  year: "",
  status: "",
  sortBy: "date",
  sortOrder: "desc",
};
export type InvoiceFilters = typeof INVOICE_FILTERS;

export function invoiceHref(inv: { id: number; status: InvoiceStatus }): string {
  return inv.status === "draft" ? `/cashflow/invoices/new?edit=${inv.id}` : `/cashflow/invoices/${inv.id}`;
}

/** The invoice date, or for a draft without one the moment it was made. */
export function invoiceMoment(inv: Pick<CashflowInvoiceSummary, "dateCreated" | "createdAt">): number {
  return inv.dateCreated ?? parseDateString(inv.createdAt).getTime();
}

export function getInvoiceYear(inv: Pick<CashflowInvoiceSummary, "bookedAt">): number {
  return Number(today(new Date(inv.bookedAt)).slice(0, 4));
}

export function matchesStatus(status: InvoiceStatus, filter: string): boolean {
  if (!filter) return true;
  return filter === "open" || filter === "sent" ? isOpenInvoice(status) : status === filter;
}

const matchesQuery = (inv: CashflowInvoiceSummary, query: string) =>
  matchesSearch(query, [inv.invoiceNumber, inv.clientName, inv.projectName, inv.name, inv.tradeNameDisplay, ...amountTexts(inv.total)]);

/** Everything but the status, so the status tabs can count what they would show. */
export function filterInvoices(invoices: CashflowInvoiceSummary[], filters: InvoiceFilters): CashflowInvoiceSummary[] {
  return invoices.filter(
    (inv) =>
      (!filters.clientId || inv.clientId === Number(filters.clientId)) &&
      (!filters.projectId || inv.projectId === Number(filters.projectId)) &&
      (!filters.year || getInvoiceYear(inv) === Number(filters.year)) &&
      matchesQuery(inv, filters.q),
  );
}

const text = (value: string | null | undefined) => value?.trim() ?? "";

function compareInvoices(a: CashflowInvoiceSummary, b: CashflowInvoiceSummary, field: string): number {
  switch (field) {
    case "number":
      return a.invoiceNumber.localeCompare(b.invoiceNumber, "nl", { numeric: true });
    case "client":
      return (
        text(a.clientName).localeCompare(text(b.clientName), "nl") ||
        text(a.projectName ?? a.name).localeCompare(text(b.projectName ?? b.name), "nl")
      );
    case "total":
      return a.total - b.total;
    default:
      return invoiceMoment(a) - invoiceMoment(b);
  }
}

export function sortInvoices(
  invoices: CashflowInvoiceSummary[],
  { sortBy, sortOrder }: Pick<InvoiceFilters, "sortBy" | "sortOrder">,
): CashflowInvoiceSummary[] {
  const direction = sortOrder === "asc" ? 1 : -1;
  return [...invoices].sort((a, b) => {
    if (sortBy === "dueDate") {
      // Invoices without a due date always come last.
      if (!a.paymentDueDate || !b.paymentDueDate) return Number(!a.paymentDueDate) - Number(!b.paymentDueDate) || b.id - a.id;
      return (a.paymentDueDate - b.paymentDueDate) * direction || b.id - a.id;
    }
    return compareInvoices(a, b, sortBy) * direction || b.id - a.id;
  });
}

/** What the status badge leaves out: how late, how long still, or when it was paid. */
export function statusDetail(
  inv: Pick<CashflowInvoiceSummary, "status" | "paymentDueDate" | "datePaid">,
  now = new Date(),
): string {
  if (inv.status === "paid") return inv.datePaid ? formatDate(inv.datePaid) : "";
  if (inv.status === "draft" || !inv.paymentDueDate) return "";
  const days = daysBetween(today(now), today(new Date(inv.paymentDueDate)));
  if (days < 0) return formatCount("cashflow.dayCount", -days);
  if (days === 0) return t("cashflow.dueToday");
  return days === 1 ? t("cashflow.dueTomorrow") : t("cashflow.dueInDays", { count: String(days) });
}

/** The invoices that need an answer: longest overdue first, then the ones that are due soonest. */
export function openInvoices<T extends Pick<CashflowInvoiceSummary, "status" | "paymentDueDate" | "id">>(invoices: T[]): T[] {
  return invoices
    .filter((inv) => isOpenInvoice(inv.status))
    .sort((a, b) => (a.paymentDueDate ?? Infinity) - (b.paymentDueDate ?? Infinity) || a.id - b.id);
}

/** How the amount of a line came about: "8 uur × € 75,00" or "Korting 10%". */
export function describeLine(
  line: Pick<CashflowInvoiceFull["lines"][number], "type" | "quantity" | "unitPrice" | "discountType" | "discountValue">,
): string {
  if (line.type === "discount") {
    const value = line.discountValue ?? 0;
    return `${t("Korting")} ${line.discountType === "percentage" ? `${amountText(value, "quantity")}%` : formatEuro(value)}`;
  }
  const unit = { hours: t("uur"), travel_costs: t("km"), service: "" }[line.type];
  return `${amountText(line.quantity, "quantity")}${unit && ` ${unit}`} × ${formatEuro(line.unitPrice)}`;
}
