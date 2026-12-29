import {
  DEFAULT_VAT_RATE,
  type DiscountType,
  effectiveQuantity,
  effectiveUnitPrice,
  type InvoiceLineType,
  type InvoiceStatus,
  lineTotals,
  sumAmounts,
  type VatRate,
  vatTotal,
} from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import type { InvoiceInput, InvoiceLineInput } from "@backend/types/cashflow";
import type { CashflowClient, CashflowInvoiceFull, CashflowKorStatus, CashflowProject, CashflowTradeName } from "@/lib/api";
import { newId } from "@/lib/ids";

export interface InvoiceLine {
  localId: string;
  date: string;
  taskDescription: string;
  quantity: number | "";
  unitPrice: number | "";
  /** Typed by hand. Any other price is the rate of the client, which follows when another client is chosen. */
  typedPrice: boolean;
  type: InvoiceLineType;
  discountType: DiscountType;
  discountValue: number | "";
  /** Null for no btw at all. Counts only without the KOR. */
  vatRate: VatRate | null;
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
    typedPrice: false,
    type: "hours",
    discountType: "percentage",
    discountValue: "",
    vatRate: DEFAULT_VAT_RATE,
  };
}

/** One more line. The same day and the same btw are the most likely, and otherwise only those have to be changed. */
export function nextLine(lines: InvoiceLine[], rate: number | null | undefined): InvoiceLine {
  const last = lines.at(-1);
  return { ...newLine(rate), date: last?.date ?? "", vatRate: last ? last.vatRate : DEFAULT_VAT_RATE };
}

export function linesOf({ lines, isKor }: Pick<CashflowInvoiceFull, "lines" | "isKor">, rate: number | null | undefined): InvoiceLine[] {
  return lines.map((line) => ({
    localId: `saved-${line.id}`,
    date: toDate(line.date),
    taskDescription: line.taskDescription,
    quantity: line.quantity,
    unitPrice: line.unitPrice,
    typedPrice: line.type !== "hours" || line.unitPrice === 0 || line.unitPrice !== rate,
    type: line.type,
    discountType: line.discountType ?? "percentage",
    discountValue: line.discountValue ?? "",
    // With the KOR nothing was chosen, so without it the usual rate applies.
    vatRate: isKor ? DEFAULT_VAT_RATE : line.vatRate,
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

/** A line nobody has filled in yet. The rate of the client and the date of the line before it may already stand there. */
export function isBlankLine(line: InvoiceLine): boolean {
  if (line.taskDescription.trim()) return false;
  if (line.type === "discount") return !line.discountValue;
  return line.quantity === "" && !(line.typedPrice && line.unitPrice);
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
    lines: lines.filter((line) => !isBlankLine(line)).map((line) => ({ ...toLineInput(line), vatRate: values.isKor ? null : line.vatRate })),
  };
}

/** What an invoice shows of its project. */
export type InvoiceProject = Pick<CashflowProject, "id" | "name" | "location">;

/** The invoice as it would be saved, to show its PDF before that. */
export function invoiceOf(
  values: InvoiceValues,
  lines: InvoiceLine[],
  { id, client, project, tradeName, paymentDueDate, turnoverBefore }: {
    id: number;
    client?: CashflowClient;
    project?: InvoiceProject;
    tradeName?: CashflowTradeName;
    paymentDueDate: number | null;
    turnoverBefore: number;
  },
): CashflowInvoiceFull {
  const { lines: input = [], ...saved } = toInvoiceInput(values, lines);
  const totals = lineTotals(input);
  const vat = vatTotal(input.map(({ type, vatRate }, index) => ({ type, vatRate: vatRate ?? null, totalCost: totals[index] })));
  return {
    id,
    invoiceNumber: saved.invoiceNumber ?? "",
    name: saved.name ?? null,
    status: values.status,
    dateCreated: saved.dateCreated ?? null,
    dateService: saved.dateService ?? null,
    paymentDueDate,
    datePaid: saved.datePaid ?? null,
    isKor: values.isKor,
    vatTotal: vat,
    turnoverBefore: turnoverBefore,
    createdAt: "",
    mailedAt: null,
    remindedAt: null,
    changedAt: null,
    projectId: project?.id ?? null,
    projectName: project?.name ?? null,
    projectLocation: project?.location ?? null,
    clientId: client?.id ?? 0,
    clientName: client?.name ?? "",
    clientAddress: client?.address ?? null,
    clientEmail: client?.email ?? null,
    clientKvk: client?.kvkNumber ?? null,
    tradeNameId: tradeName?.id ?? null,
    tradeNameDisplay: tradeName?.displayName ?? null,
    tradeNameAddress: tradeName?.address ?? null,
    tradeNameIban: tradeName?.iban ?? null,
    tradeNameKvk: tradeName?.kvkNumber ?? null,
    tradeNameVat: tradeName?.vatNumber ?? null,
    lines: input.map((line, index) => ({
      id: index,
      invoiceId: id,
      date: line.date ?? null,
      taskDescription: line.taskDescription,
      quantity: effectiveQuantity(line),
      unitPrice: effectiveUnitPrice(line),
      totalCost: totals[index],
      type: line.type,
      discountType: line.discountType ?? null,
      discountValue: line.discountValue ?? null,
      vatRate: line.vatRate ?? null,
    })),
    total: sumAmounts([...totals, vat]),
  };
}

/** The hourly rate of a newly chosen client, on the lines where no other price was typed. */
export function withClientRate(lines: InvoiceLine[], rate: number | null | undefined): InvoiceLine[] {
  return lines.map((line) => (line.type === "hours" && !line.typedPrice ? { ...line, unitPrice: rate ?? "" } : line));
}

/** An hourly rate says nothing about a kilometre or a fixed price, so it goes and comes back with the type. */
export function withLineType(line: InvoiceLine, type: InvoiceLineType, rate: number | null | undefined): InvoiceLine {
  if (line.typedPrice) return { ...line, type };
  return { ...line, type, unitPrice: type === "hours" ? (rate ?? "") : "" };
}

/**
 * Who sends an invoice when nobody chose: the trade name of the project, else the one on the last invoice to this client,
 * else the only one there is.
 */
export function usualSender(
  tradeNames: Pick<CashflowTradeName, "id">[],
  client: Pick<CashflowClient, "lastTradeNameId"> | null | undefined,
  project: Pick<CashflowProject, "tradeNameId"> | null | undefined,
): number | "" {
  return project?.tradeNameId ?? client?.lastTradeNameId ?? (tradeNames.length === 1 ? tradeNames[0].id : "");
}

/** The same text for the same input, to see whether anything that is saved was changed. */
export function formFingerprint(values: InvoiceValues, lines: InvoiceLine[]): string {
  return JSON.stringify(toInvoiceInput(values, lines));
}

/**
 * What was charged in the year of this invoice, without this one. A sent invoice with the same date only looks
 * at what came before it: later ones do not put it over the limit.
 */
export function turnoverBeforeInvoice(kor: CashflowKorStatus, dateCreated: string, saved: CashflowInvoiceFull | null): number {
  const counts = saved !== null && saved.status !== "draft";
  if (counts && toDate(saved.dateCreated) === dateCreated) return saved.turnoverBefore;
  const year = (dateCreated || today()).slice(0, 4);
  const turnover = kor.years.find((entry) => entry.year === Number(year))?.turnover ?? 0;
  const isInIt = counts && toDate(saved.dateCreated).slice(0, 4) === year;
  return isInIt ? sumAmounts([turnover, saved.vatTotal, -saved.total]) : turnover;
}
