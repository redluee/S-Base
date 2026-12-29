import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { getServicePeriod } from "../cashflow-service-period";

function lineWarnings(line: CashflowInvoiceFull["lines"][number]): string[] {
  const missing: string[] = [];
  if (!line.taskDescription?.trim()) missing.push("cashflow.missing.lineDescription");
  if (line.type === "discount") {
    if (!line.discountValue || line.discountValue <= 0) missing.push("cashflow.missing.lineDiscount");
    return missing;
  }
  if (!line.quantity || line.quantity <= 0) missing.push("cashflow.missing.lineQuantity");
  if (line.unitPrice === null || line.unitPrice < 0) missing.push("cashflow.missing.linePrice");
  return missing;
}

/** What a client would miss on this invoice. An empty list means that it is ready to be sent. */
export function invoiceWarnings(invoice: CashflowInvoiceFull): string[] {
  const missing: string[] = [];
  if (!invoice.invoiceNumber.trim()) missing.push("cashflow.missing.number");
  if (!invoice.tradeNameDisplay) missing.push("cashflow.missing.sender");
  else if (!invoice.tradeNameIban) missing.push("cashflow.missing.iban");
  if (!invoice.projectName?.trim() && !invoice.name?.trim()) missing.push("cashflow.missing.subject");
  if (!invoice.dateCreated) missing.push("cashflow.missing.date");
  if (!getServicePeriod(invoice)) missing.push("cashflow.missing.servicePeriod");
  if (!invoice.paymentDueDate) missing.push("cashflow.missing.dueDate");
  if (invoice.lines.length === 0) missing.push("cashflow.missing.lines");
  return [
    ...missing.map((key) => t(key)),
    ...invoice.lines.flatMap((line, index) =>
      lineWarnings(line).map((key) => t("cashflow.missing.onLine", { position: String(index + 1), text: t(key) })),
    ),
  ];
}
