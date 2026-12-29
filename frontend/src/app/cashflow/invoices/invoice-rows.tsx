import type { CashflowInvoiceSummary } from "@/lib/api";
import { formatEuro } from "../cashflow-format";
import { ListRow } from "../list-row";
import { invoiceHref, invoiceLine, type RowDate, statusNote } from "./invoice-utils";

/** An invoice in a list. Everything else about it, and what can be done with it, is on the page it opens. */
export function InvoiceRow({ invoice, rowDate }: { invoice: CashflowInvoiceSummary; rowDate?: RowDate }) {
  return (
    <ListRow
      title={invoice.clientName}
      meta={invoiceLine(invoice, rowDate)}
      value={formatEuro(invoice.total)}
      note={statusNote(invoice)}
      noteTone={invoice.status === "overdue" ? "danger" : "quiet"}
      href={invoiceHref(invoice)}
    />
  );
}
