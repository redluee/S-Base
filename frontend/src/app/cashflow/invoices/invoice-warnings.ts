import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { exceedsKor } from "../kor-text";

export interface InvoiceWarning {
  /** What is missing, such as "cashflow.missing.iban". */
  key: string;
  text: string;
  /** Where the gap can be filled: on the invoice itself, or with the trade name or the client. */
  where: "invoice" | "sender" | "client";
}

function lineWarnings(line: CashflowInvoiceFull["lines"][number], needsDate: boolean): string[] {
  const missing: string[] = [];
  // Travel costs and a discount say what they are by themselves.
  const needsText = line.type !== "travel_costs" && line.type !== "discount";
  if (needsText && !line.taskDescription?.trim()) missing.push("cashflow.missing.lineDescription");
  if (line.type === "discount") {
    if (!line.discountValue || line.discountValue <= 0) missing.push("cashflow.missing.lineDiscount");
    return missing;
  }
  if (needsDate && !line.date) missing.push("cashflow.missing.lineDate");
  if (!line.quantity) missing.push("cashflow.missing.lineQuantity");
  return missing;
}

/** No btw is right for some work, but then the invoice has to say why. On older invoices the btw is a line of its own. */
const lacksVat = ({ isKor, lines }: CashflowInvoiceFull) =>
  !isKor &&
  lines.some((line) => line.type !== "discount" && line.vatRate === null) &&
  !lines.some((line) => /\bbtw\b/i.test(line.taskDescription ?? ""));

/** Who fills in the address can fill in a missing e-mail address right away, so that is said in one go. */
const textOf = (key: string, { clientEmail }: CashflowInvoiceFull) =>
  t(key === "cashflow.missing.clientAddress" && !clientEmail ? "cashflow.missing.clientAddressAndEmail" : key);

/** What a client would miss on this invoice. An empty list means that it is ready to be sent. */
export function invoiceWarnings(invoice: CashflowInvoiceFull): InvoiceWarning[] {
  const missing: [boolean, InvoiceWarning["where"], string][] = [
    [!invoice.invoiceNumber.trim(), "invoice", "cashflow.missing.number"],
    [!invoice.tradeNameDisplay, "invoice", "cashflow.missing.sender"],
    [!!invoice.tradeNameDisplay && !invoice.tradeNameAddress?.trim(), "sender", "cashflow.missing.senderAddress"],
    [!!invoice.tradeNameDisplay && !invoice.tradeNameIban?.trim(), "sender", "cashflow.missing.iban"],
    [!invoice.clientAddress?.trim(), "client", "cashflow.missing.clientAddress"],
    [!invoice.dateCreated, "invoice", "cashflow.missing.date"],
    [invoice.vatTotal !== 0 && !!invoice.tradeNameDisplay && !invoice.tradeNameVat?.trim(), "sender", "cashflow.missing.vatNumber"],
    [lacksVat(invoice), "invoice", "cashflow.missing.vat"],
    [exceedsKor(invoice), "invoice", "cashflow.missing.kor"],
    [invoice.lines.length === 0, "invoice", "cashflow.missing.lines"],
  ];
  return [
    ...missing.filter(([applies]) => applies).map(([, where, key]) => ({ key, where, text: textOf(key, invoice) })),
    ...invoice.lines.flatMap((line, index) =>
      lineWarnings(line, !invoice.dateService).map((key) => ({
        key,
        where: "invoice" as const,
        text: t("cashflow.missing.onLine", { position: String(index + 1), text: t(key) }),
      })),
    ),
  ];
}
