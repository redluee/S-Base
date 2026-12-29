import { today } from "./dates";

export const INVOICE_STATUSES = ["draft", "sent", "paid", "overdue"] as const;
export type InvoiceStatus = (typeof INVOICE_STATUSES)[number];
export const OPEN_INVOICE_STATUSES: readonly InvoiceStatus[] = ["sent", "overdue"];

export function isOpenInvoice(status: InvoiceStatus): boolean {
  return OPEN_INVOICE_STATUSES.includes(status);
}

export function isReminder(invoice: { status: InvoiceStatus; total: number }): boolean {
  return invoice.status === "overdue" && invoice.total > 0;
}

export interface MailLog {
  mailedAt: number | null;
  remindedAt: number | null;
  changedAt: number | null;
}

export function hasNewerVersion({ mailedAt, remindedAt, changedAt }: MailLog): boolean {
  const lastMail = Math.max(mailedAt ?? 0, remindedAt ?? 0);
  return lastMail > 0 && (changedAt ?? 0) > lastMail;
}

export const INVOICE_LINE_TYPES = ["hours", "service", "travel_costs", "discount"] as const;
export type InvoiceLineType = (typeof INVOICE_LINE_TYPES)[number];
export const DISCOUNT_TYPES = ["percentage", "amount"] as const;
export type DiscountType = (typeof DISCOUNT_TYPES)[number];

export const DEFAULT_EXPENSE_CATEGORY = "Overig";

export const DEFAULT_PAYMENT_TERM_DAYS = 14;
export const MIN_PAYMENT_TERM_DAYS = 1;
export const MAX_PAYMENT_TERM_DAYS = 365;
const DAY_MS = 86_400_000;

export function isValidPaymentTerm(days: number): boolean {
  return Number.isInteger(days) && days >= MIN_PAYMENT_TERM_DAYS && days <= MAX_PAYMENT_TERM_DAYS;
}

export function computePaymentDueDate(dateCreated: number | null | undefined, paymentTermDays: number): number | null {
  if (dateCreated === null || dateCreated === undefined) return null;
  return dateCreated + paymentTermDays * DAY_MS;
}

export interface DatedInvoice {
  status: InvoiceStatus;
  clientId: number;
  dateCreated: number | null;
  paymentDueDate: number | null;
}

export function keepsPaymentDueDate(
  stored: DatedInvoice,
  edited: Pick<DatedInvoice, "clientId" | "dateCreated">,
): boolean {
  return (
    stored.status !== "draft" &&
    stored.paymentDueDate !== null &&
    stored.clientId === edited.clientId &&
    stored.dateCreated === edited.dateCreated
  );
}

export interface PricedLine {
  type: InvoiceLineType;
  quantity?: number | null;
  unitPrice?: number | null;
  discountType?: DiscountType | null;
  discountValue?: number | null;
}

export function effectiveQuantity(line: PricedLine): number {
  return line.type === "discount" || !line.quantity ? 1 : line.quantity;
}

export function effectiveUnitPrice(line: PricedLine): number {
  return line.type === "discount" ? 0 : (line.unitPrice ?? 0);
}

export function roundToCents(amount: number): number {
  return Math.round(Number((amount * 100).toPrecision(12))) / 100 + 0;
}

export function sumAmounts(amounts: number[]): number {
  return roundToCents(amounts.reduce((sum, amount) => sum + amount, 0));
}

export function lineTotals<T extends PricedLine>(lines: T[]): number[] {
  const amountOf = (l: T) => roundToCents(effectiveQuantity(l) * effectiveUnitPrice(l));
  const subtotal = sumAmounts(lines.filter((l) => l.type !== "discount").map(amountOf));
  return lines.map((l) => {
    if (l.type !== "discount") return amountOf(l);
    const value = l.discountValue ?? 0;
    return 0 - roundToCents(l.discountType === "percentage" ? (subtotal * value) / 100 : Math.abs(value));
  });
}

export function computeInvoiceStatus(
  status: InvoiceStatus,
  paymentDueDate: number | null,
  dateCreated: number | null,
  now: number,
): InvoiceStatus {
  if (status === "paid" || status === "draft") return status;
  if (paymentDueDate && today(new Date(paymentDueDate)) < today(new Date(now))) return "overdue";
  if (dateCreated) return "sent";
  return status;
}

export function invoicePdfFilename(invoiceNumber: string): string {
  return `factuur-${invoiceNumber}.pdf`;
}
