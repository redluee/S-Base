import { TriangleAlert } from "lucide-react";
import Link from "next/link";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS } from "../styles";
import type { InvoiceWarning } from "./invoice-warnings";

const LINK = cn(
  "inline-flex min-h-9 cursor-pointer items-center rounded font-medium underline decoration-amber-200/60 underline-offset-4 hover:decoration-amber-200 pointer-coarse:min-h-11",
  FOCUS,
);

/** Where each gap can be filled. */
function placesFor(invoice: CashflowInvoiceFull): Record<InvoiceWarning["where"], { label: string; href: string }> {
  return {
    invoice: { label: "cashflow.completeInvoice", href: `/cashflow/invoices/new?edit=${invoice.id}` },
    sender: { label: "cashflow.completeTradeName", href: `/cashflow/trade-names?edit=${invoice.tradeNameId}` },
    client: { label: "cashflow.completeClient", href: `/cashflow/clients?edit=${invoice.clientId}` },
  };
}

/** What is still missing on an invoice before it can go to a client. With `invoice` it links to where that is filled in. */
export function MissingList({ warnings, invoice, onEdit }: {
  warnings: InvoiceWarning[];
  invoice?: CashflowInvoiceFull;
  /** For the invoice form, which is already under this window. */
  onEdit?: () => void;
}) {
  if (warnings.length === 0) return null;
  const places = invoice && placesFor(invoice);
  const gaps = [...new Set(warnings.map((warning) => warning.where))];
  return (
    <div className="rounded-lg bg-amber-400/10 px-3 py-2.5 text-sm text-amber-200 ring-1 ring-amber-400/25">
      <p className="flex items-center gap-2 font-medium">
        <TriangleAlert className="size-4 shrink-0" aria-hidden="true" />
        {t("cashflow.missingTitle")}
      </p>
      <ul className="mt-1 list-disc space-y-0.5 pl-6">
        {warnings.map((warning) => (
          <li key={warning.text}>{warning.text}</li>
        ))}
      </ul>
      {places && (
        <p className="mt-1 flex flex-wrap gap-x-5 pl-6">
          {gaps.map((where) =>
            where === "invoice" && onEdit ? (
              <button key={where} type="button" onClick={onEdit} className={LINK}>
                {t(places[where].label)}
              </button>
            ) : (
              <Link key={where} href={places[where].href} className={LINK}>
                {t(places[where].label)}
              </Link>
            ),
          )}
        </p>
      )}
    </div>
  );
}
