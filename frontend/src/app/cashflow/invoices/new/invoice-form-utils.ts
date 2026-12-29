import { type DiscountType, type InvoiceLineType, type InvoiceStatus, lineTotals } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import type { InvoiceInput, InvoiceLineInput } from "@backend/types/cashflow";
import type { CashflowInvoiceFull } from "@/lib/api";
import { newId } from "@/lib/ids";

export interface InvoiceLine {
  localId: string;
  date: string;
  taskDescription: string;
  quantity: number | "";
  unitPrice: number | "";
  type: InvoiceLineType;
  discountType: DiscountType;
  discountValue: number | "";
}

export interface InvoiceValues {
  clientId: number | "";
  projectId: number | "";
  tradeNameId: number | "";
  invoiceNumber: string;
  name: string;
  dateCreated: string;
  dateService: string;
  /** The service period follows from the dates of the lines. */
  automaticPeriod: boolean;
  status: Exclude<InvoiceStatus, "overdue">;
  datePaid: string;
  isKor: boolean;
}

export function toTs(dateStr: string): number | null {
  return dateStr ? new Date(dateStr).getTime() : null;
}

export function toDate(ts: number | null | undefined): string {
  return ts ? today(new Date(ts)) : "";
}

/** The line a form opens with needs a fixed id: the server and the browser both make it. */
export function newLine(rate: number | null | undefined, localId = newId()): InvoiceLine {
  return {
    localId,
    date: "",
    taskDescription: "",
    quantity: "",
    unitPrice: rate ?? "",
    type: "hours",
    discountType: "percentage",
    discountValue: "",
  };
}

export function linesOf(invoice: CashflowInvoiceFull): InvoiceLine[] {
  return invoice.lines.map((line) => ({
    localId: `saved-${line.id}`,
    date: toDate(line.date),
    taskDescription: line.taskDescription,
    quantity: line.quantity,
    unitPrice: line.unitPrice,
    type: line.type,
    discountType: line.discountType ?? "percentage",
    discountValue: line.discountValue ?? "",
  }));
}

export function valuesOf(invoice: CashflowInvoiceFull): InvoiceValues {
  return {
    clientId: invoice.clientId,
    projectId: invoice.projectId ?? "",
    tradeNameId: invoice.tradeNameId ?? "",
    invoiceNumber: invoice.invoiceNumber,
    name: invoice.name ?? "",
    dateCreated: toDate(invoice.dateCreated) || (invoice.status === "draft" ? today() : ""),
    dateService: toDate(invoice.dateService),
    automaticPeriod: invoice.dateService === null,
    // Whether an invoice is overdue follows from its due date, so it can not be chosen.
    status: invoice.status === "overdue" ? "sent" : invoice.status,
    datePaid: toDate(invoice.datePaid),
    isKor: invoice.isKor ?? true,
  };
}

/** A line nobody has filled in yet. The price of the client may already stand there. */
export function isBlankLine(line: InvoiceLine): boolean {
  if (line.taskDescription.trim() || line.date) return false;
  if (line.type === "discount") return !line.discountValue;
  return line.quantity === "" && (line.type === "hours" || !line.unitPrice);
}

const numberOrNull = (value: number | "") => (value === "" ? null : value);

export function toLineInput(line: InvoiceLine): InvoiceLineInput {
  const isDiscount = line.type === "discount";
  return {
    taskDescription: line.taskDescription,
    date: toTs(line.date),
    type: line.type,
    quantity: isDiscount ? null : numberOrNull(line.quantity),
    unitPrice: isDiscount ? null : numberOrNull(line.unitPrice),
    discountType: isDiscount ? line.discountType : null,
    discountValue: isDiscount ? numberOrNull(line.discountValue) : null,
  };
}

/** The amount per line, in the same order. A line that is still blank counts for nothing and is not saved. */
export function lineAmounts(lines: InvoiceLine[]): number[] {
  const filled = lines.filter((line) => !isBlankLine(line));
  const totals = lineTotals(filled.map(toLineInput));
  return lines.map((line) => totals[filled.indexOf(line)] ?? 0);
}

export function toInvoiceInput(values: InvoiceValues, lines: InvoiceLine[]): InvoiceInput {
  return {
    clientId: Number(values.clientId),
    projectId: values.projectId || null,
    tradeNameId: values.tradeNameId || null,
    invoiceNumber: values.invoiceNumber.trim(),
    name: values.name.trim() || null,
    dateCreated: toTs(values.dateCreated),
    dateService: values.automaticPeriod ? null : toTs(values.dateService),
    datePaid: values.status === "paid" ? (toTs(values.datePaid) ?? undefined) : null,
    status: values.status,
    isKor: values.isKor,
    lines: lines.filter((line) => !isBlankLine(line)).map(toLineInput),
  };
}

/**
 * The hourly rate of a newly chosen client, on the lines where no other price was typed: those without a price
 * and those that still have the rate of the client before.
 */
export function withClientRate(
  lines: InvoiceLine[],
  before: number | null | undefined,
  after: number | null | undefined,
): InvoiceLine[] {
  return lines.map((line) => {
    const untouched = !line.unitPrice || line.unitPrice === before;
    return line.type === "hours" && untouched ? { ...line, unitPrice: after ?? "" } : line;
  });
}

/** An hourly rate says nothing about a kilometre or a fixed price, so it goes and comes back with the type. */
export function withLineType(line: InvoiceLine, type: InvoiceLineType, rate: number | null | undefined): InvoiceLine {
  if (type === "hours") return { ...line, type, unitPrice: line.unitPrice || (rate ?? "") };
  return { ...line, type, unitPrice: line.unitPrice === rate ? "" : line.unitPrice };
}

/** The same text for the same input, to see whether anything was changed since the last save. */
export function formFingerprint(values: InvoiceValues, lines: InvoiceLine[]): string {
  return JSON.stringify([values, lines.filter((line) => !isBlankLine(line)).map(toLineInput)]);
}
