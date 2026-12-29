import { DEFAULT_VAT_RATE, type InvoiceStatus, isOpenInvoice, sumAmounts, type VatRate } from "@backend/shared/cashflow";
import { daysBetween, parseDateString, today } from "@backend/shared/dates";
import type { CashflowInvoiceFull, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { amountText, formatCount, formatDate, formatEuro, formatPrice } from "../cashflow-format";
import { amountTexts, matchesSearch } from "../search";
import { isOnDate, takeDate } from "./date-search";

/** The orders of the list, the usual one first. */
export const SORTS = [
  { by: "date", order: "desc", label: "cashflow.sort.newest" },
  { by: "date", order: "asc", label: "cashflow.sort.oldest" },
  { by: "dueDate", order: "asc", label: "cashflow.sort.dueFirst" },
  { by: "dueDate", order: "desc", label: "cashflow.sort.dueLast" },
  { by: "total", order: "desc", label: "cashflow.sort.highest" },
  { by: "total", order: "asc", label: "cashflow.sort.lowest" },
  { by: "client", order: "asc", label: "Klant (A - Z)" },
  { by: "client", order: "desc", label: "Klant (Z - A)" },
  { by: "number", order: "desc", label: "Factuurnummer (aflopend)" },
  { by: "number", order: "asc", label: "Factuurnummer (oplopend)" },
];

/** The groups an invoice list can be narrowed to. "open" is everything that still has to be paid. */
export const STATUS_FILTERS = ["", "open", "overdue", "draft", "paid"] as const;

export const INVOICE_FILTERS = {
  q: "",
  clientId: "",
  projectId: "",
  year: "",
  status: "",
  sortBy: SORTS[0].by,
  sortOrder: SORTS[0].order,
  /** How many rows are in view, once more of them were asked for. */
  show: "",
};
export type InvoiceFilters = typeof INVOICE_FILTERS;

/** The chosen order. An address with an order that does not exist gets the usual one. */
export const sortOf = ({ sortBy, sortOrder }: Pick<InvoiceFilters, "sortBy" | "sortOrder">) =>
  SORTS.find(({ by, order }) => by === sortBy && order === sortOrder) ?? SORTS[0];

/** The chosen status. Older addresses have "sent" for what is now "open". */
export function statusOf({ status }: Pick<InvoiceFilters, "status">): (typeof STATUS_FILTERS)[number] {
  return status === "sent" ? "open" : (STATUS_FILTERS.find((known) => known === status) ?? "");
}

export const PAGE_SIZE = 50;

export function rowsInView(show: string): number {
  const count = Number(show);
  return Number.isInteger(count) && count > PAGE_SIZE ? count : PAGE_SIZE;
}

export function invoiceHref(inv: { id: number; status: InvoiceStatus }): string {
  return inv.status === "draft" ? `/cashflow/invoices/new?edit=${inv.id}` : `/cashflow/invoices/${inv.id}`;
}

/** The invoice date. A draft without one is of the day of the work, or else of the moment it was made. */
export function invoiceMoment({
  dateCreated,
  dateService,
  createdAt,
}: Pick<CashflowInvoiceSummary, "dateCreated" | "dateService" | "createdAt">): number {
  return dateCreated ?? dateService ?? parseDateString(createdAt).getTime();
}

/** "2026-12" */
const monthOf = (timestamp: number) => today(new Date(timestamp)).slice(0, 7);
export const yearOf = (timestamp: number) => Number(monthOf(timestamp).slice(0, 4));

/** The value of the year filter for "paid in this year", next to a plain year for the date on the invoice. */
export const paidIn = (year: number) => `paid-${year}`;

function matchesYear(inv: CashflowInvoiceSummary, filter: string): boolean {
  if (!filter) return true;
  if (filter === String(yearOf(invoiceMoment(inv)))) return true;
  return inv.status === "paid" && filter === paidIn(yearOf(inv.bookedAt));
}

/** The years to choose from, newest first. The chosen one is always among them. */
export function yearOptions(invoices: CashflowInvoiceSummary[], chosen: string): { dated: number[]; paid: number[] } {
  const paidYear = Number(/^paid-(\d+)$/.exec(chosen)?.[1]);
  const newestFirst = (years: number[]) => [...new Set(years.filter(Boolean))].sort((a, b) => b - a);
  return {
    dated: newestFirst([...invoices.map((inv) => yearOf(invoiceMoment(inv))), Number(chosen)]),
    paid: newestFirst([...invoices.filter((inv) => inv.status === "paid").map((inv) => yearOf(inv.bookedAt)), paidYear]),
  };
}

export function matchesStatus(status: InvoiceStatus, filter: string): boolean {
  if (!filter) return true;
  return filter === "open" || filter === "sent" ? isOpenInvoice(status) : status === filter;
}

/** Every word that was typed is on the invoice. A date can also be the one of the invoice; its words then count as one. */
function queryMatcher(query: string): (inv: CashflowInvoiceSummary) => boolean {
  const typed = takeDate(query);
  return (inv) => {
    const texts = [
      inv.invoiceNumber,
      inv.clientName,
      inv.projectName,
      inv.name,
      inv.tradeNameDisplay,
      inv.lineText,
      ...amountTexts(inv.total),
    ];
    if (!typed) return matchesSearch(query, texts);
    // An invoice without a date is in the list under the month it was made in, but it is not of one day.
    const dated = (inv.dateCreated !== null || !typed.date.day) && isOnDate(invoiceMoment(inv), typed.date);
    return (dated || matchesSearch(typed.written, texts)) && matchesSearch(typed.rest, texts);
  };
}

/** Everything but the status, so each status can say how many invoices it would show. */
export function filterInvoices(invoices: CashflowInvoiceSummary[], filters: InvoiceFilters): CashflowInvoiceSummary[] {
  const matchesQuery = queryMatcher(filters.q);
  return invoices.filter(
    (inv) =>
      (!filters.clientId || inv.clientId === Number(filters.clientId)) &&
      (!filters.projectId || inv.projectId === Number(filters.projectId)) &&
      matchesYear(inv, filters.year) &&
      matchesQuery(inv),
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

export interface InvoiceGroup {
  /** "2026-12", or null for the drafts. */
  month: string | null;
  /** Of every invoice in this group, also those that are not in view yet. */
  total: number;
  invoices: CashflowInvoiceSummary[];
}

export const invoiceTotal = (invoices: Pick<CashflowInvoiceSummary, "total">[]) => sumAmounts(invoices.map((inv) => inv.total));

/**
 * The first `shown` invoices of a list that is sorted by date: first the drafts, which still have to be sent, then the
 * others per month. So the total next to a heading is always the sum of the rows under it.
 */
export function invoiceGroups(sorted: CashflowInvoiceSummary[], shown: number): InvoiceGroup[] {
  const byMonth = new Map<string | null, CashflowInvoiceSummary[]>([[null, []]]);
  for (const inv of sorted) {
    const month = inv.status === "draft" ? null : monthOf(invoiceMoment(inv));
    const known = byMonth.get(month);
    if (known) known.push(inv);
    else byMonth.set(month, [inv]);
  }
  const groups: InvoiceGroup[] = [];
  let left = shown;
  for (const [month, all] of byMonth) {
    if (left <= 0) break;
    if (all.length > 0) groups.push({ month, total: invoiceTotal(all), invoices: all.slice(0, left) });
    left -= all.length;
  }
  return groups;
}

const STATUS_WORDS: Record<InvoiceStatus, string> = {
  draft: "Concept",
  sent: "Openstaand",
  overdue: "Te laat",
  paid: "Betaald",
};

export const statusWord = (status: InvoiceStatus) => t(STATUS_WORDS[status]);

/** The status in a word, and of an invoice that is late how many days. */
export function statusNote(inv: Pick<CashflowInvoiceSummary, "status" | "paymentDueDate">, now = new Date()): string {
  if (inv.status !== "overdue" || !inv.paymentDueDate) return statusWord(inv.status);
  return formatCount("cashflow.daysOverdue", daysBetween(today(new Date(inv.paymentDueDate)), today(now)));
}

/** Which date a row shows: the one under the heading of its month, the one of the invoice or of a draft among drafts, or when it has to be paid. */
export type RowDate = "inMonth" | "invoice" | "draft" | "due";

/** The one short line of an invoice in a list: "2026-022 · 20 dec". */
export function invoiceLine(
  inv: Pick<CashflowInvoiceSummary, "invoiceNumber" | "dateCreated" | "paymentDueDate">,
  rowDate: RowDate = "invoice",
  now = new Date(),
): string {
  const isDue = rowDate === "due" && inv.paymentDueDate !== null;
  const date = isDue ? inv.paymentDueDate : inv.dateCreated;
  if (!date) return `${inv.invoiceNumber} · ${t("cashflow.withoutDate")}`;
  const sayYear = rowDate !== "inMonth" && yearOf(date) !== yearOf(now.getTime());
  const text = formatDate(date, sayYear ? "short" : "day");
  return `${inv.invoiceNumber} · ${isDue ? t("cashflow.payBefore", { date: text }) : text}`;
}

/** What the work was: the project, the subject or both. */
export function invoiceWork({ projectName, name }: Pick<CashflowInvoiceSummary, "projectName" | "name">): string {
  return [...new Set([text(projectName), text(name)])].filter(Boolean).join(" · ");
}

/** When it has to be paid or was paid, for a column of its own. A draft has nothing to pay yet. */
export function paymentNote({ status, paymentDueDate, datePaid }: Pick<CashflowInvoiceSummary, "status" | "paymentDueDate" | "datePaid">): string {
  if (status === "paid") return datePaid ? t("cashflow.paidAt", { date: formatDate(datePaid, "day") }) : "";
  return isOpenInvoice(status) && paymentDueDate ? t("cashflow.payBefore", { date: formatDate(paymentDueDate, "day") }) : "";
}

/** What the status leaves out: how late, how long still, or when it was paid. */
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

/** Money that came in before the invoice was made can be right, but is more often a wrong year or month. */
export function earlyPaymentHint(datePaid: string, dateCreated: number | null): string {
  const isEarly = datePaid !== "" && dateCreated !== null && datePaid < today(new Date(dateCreated));
  return isEarly ? t("cashflow.paidBeforeInvoice", { date: formatDate(dateCreated, "long") }) : "";
}

/** The invoices that need an answer: longest overdue first, then the ones that are due soonest. */
export function openInvoices<T extends Pick<CashflowInvoiceSummary, "status" | "paymentDueDate" | "id">>(invoices: T[]): T[] {
  return invoices
    .filter((inv) => isOpenInvoice(inv.status))
    .sort((a, b) => (a.paymentDueDate ?? Infinity) - (b.paymentDueDate ?? Infinity) || a.id - b.id);
}

const TYPE_NAMES = { hours: "", service: "", travel_costs: "Reiskosten", discount: "Korting" };

/** What a line is called. Travel costs and a discount need no description of their own. */
export function lineTitle(line: Pick<CashflowInvoiceFull["lines"][number], "type" | "taskDescription">): string {
  const type = TYPE_NAMES[line.type];
  return line.taskDescription.trim() || (type && t(type));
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
  return `${amountText(line.quantity, "quantity")}${unit && ` ${unit}`} × ${formatPrice(line.unitPrice)}`;
}

/** The btw of a line as far as it is not the usual one: "9% btw". A discount has none of its own. */
export function vatNote(line: Pick<CashflowInvoiceFull["lines"][number], "type" | "vatRate">): string {
  if (line.type === "discount" || line.vatRate === DEFAULT_VAT_RATE) return "";
  return line.vatRate === null ? t("cashflow.withoutVat") : vatName(line.vatRate);
}

export const vatName = (rate: VatRate) => t("cashflow.vatOf", { rate: String(rate) });
