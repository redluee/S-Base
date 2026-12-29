import type { CashflowInvoiceSummary } from "@/lib/api";
import { formatEuro } from "../cashflow-format";
import { ListRow } from "../list-row";
import { invoiceHref, invoiceLine, statusNote } from "./invoice-utils";

/** An invoice in a list. Everything else about it, and what can be done with it, is on the page it opens. */
export function InvoiceRow({ invoice }: { invoice: CashflowInvoiceSummary }) {
  return (
    <ListRow
      title={invoice.clientName}
      meta={invoiceLine(invoice)}
      value={formatEuro(invoice.total)}
      note={statusNote(invoice)}
      noteTone={invoice.status === "overdue" ? "danger" : "quiet"}
      href={invoiceHref(invoice)}
    />
  );
}
