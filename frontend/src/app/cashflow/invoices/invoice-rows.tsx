import type { CashflowInvoiceSummary } from "@/lib/api";
import { formatDate, formatEuro } from "../cashflow-format";
import { STATUS_LOOKS } from "../hues";
import { RowIcon } from "../icon-tile";
import { ListRow, type WideRow } from "../list-row";
import { invoiceHref, invoiceLine, invoiceWork, paymentNote, type RowDate, statusNote } from "./invoice-utils";

/** What a desktop has room for: what the invoice is for, its number, its date and when it has to be or was paid. */
const wideRow = (invoice: CashflowInvoiceSummary, rowDate?: RowDate): WideRow => ({
  meta: invoiceWork(invoice),
  columns: [
    { key: "number", text: invoice.invoiceNumber, width: "w-22" },
    { key: "date", text: formatDate(invoice.dateCreated, rowDate === "inMonth" ? "day" : "short"), width: rowDate === "inMonth" ? "w-16" : "w-26" },
    // Drafts under a heading of their own have nothing to pay yet, so there the room is for the name.
    ...(rowDate === "draft" ? [] : [{ key: "payment", text: paymentNote(invoice), width: "w-32 max-xl:hidden" }]),
  ],
});

/** An invoice in a list. Everything else about it, and what can be done with it, is on the page it opens. */
export function InvoiceRow({ invoice, rowDate, index, isWide, hidesClient }: {
  invoice: CashflowInvoiceSummary;
  rowDate?: RowDate;
  index?: number;
  /** Has the whole width of a desktop. */
  isWide?: boolean;
  /** For the invoices of one client: then it is about what the work was. */
  hidesClient?: boolean;
}) {
  const line = invoiceLine(invoice, rowDate);
  const work = invoiceWork(invoice);
  return (
    <ListRow
      lead={<RowIcon {...STATUS_LOOKS[invoice.status]} />}
      index={index}
      title={hidesClient ? work || invoice.invoiceNumber : invoice.clientName}
      meta={line}
      wide={isWide ? wideRow(invoice, rowDate) : undefined}
      value={formatEuro(invoice.total)}
      note={rowDate === "draft" ? undefined : statusNote(invoice)}
      noteTone={invoice.status === "overdue" ? "danger" : "quiet"}
      href={invoiceHref(invoice)}
    />
  );
}
