import { sumAmounts } from "@backend/shared/cashflow";
import { ChevronRight } from "lucide-react";
import Link from "next/link";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount, formatEuro } from "../cashflow-format";
import { InvoiceRow } from "../invoices/invoice-rows";
import { GROUP, ONE_LINE, ROW, SECTION_TITLE } from "../styles";
import { receivables } from "./receivables";

const SHOWN = 3;

function ListLink({ href, label, detail }: { href: string; label: string; detail?: string }) {
  return (
    <li>
      <Link href={href} className={cn(ROW, "min-h-12 gap-3 max-[19rem]:flex-nowrap")}>
        <span className={cn(ONE_LINE, "min-w-0 flex-1 text-sm font-semibold text-fin-fg")}>
          {label}
          {detail && <span className="font-medium text-fin-muted"> · {detail}</span>}
        </span>
        <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
      </Link>
    </li>
  );
}

/** What still has to be paid, the longest overdue first, and what still has to be sent. */
export function ToReceive({ invoices }: { invoices: CashflowInvoiceSummary[] }) {
  const { open, overdue, drafts, nothingSent } = receivables(invoices);
  const nothingOpen = invoices.length === 0 ? "cashflow.noInvoicesYet" : nothingSent ? "cashflow.nothingSent" : "cashflow.allPaid";
  return (
    <section aria-labelledby="to-receive" className="flex flex-col gap-3">
      <div className="flex flex-col gap-1 px-1">
        <h2 id="to-receive" className={SECTION_TITLE}>
          {t("cashflow.toReceive")}
        </h2>
        <p className="fin-num text-fin-stat text-fin-strong">{formatEuro(sumAmounts(open.map((invoice) => invoice.total)))}</p>
        <p className="text-sm font-medium text-fin-muted">
          {open.length === 0 ? t(nothingOpen) : formatCount("cashflow.invoiceCount", open.length)}
          {overdue > 0 && (
            <>
              {" · "}
              <span className="text-fin-danger">{formatCount("cashflow.overdueCount", overdue)}</span>
            </>
          )}
        </p>
      </div>
      {open.length > 0 && (
        <ul aria-label={t("cashflow.toReceive")} className={GROUP}>
          {open.slice(0, SHOWN).map((invoice) => (
            <InvoiceRow key={invoice.id} invoice={invoice} rowDate="due" />
          ))}
          {open.length > SHOWN && <ListLink href="/cashflow/invoices?status=open" label={t("cashflow.showAllOpen")} />}
        </ul>
      )}
      {drafts > 0 && (
        <ul aria-label={t("cashflow.drafts")} className={GROUP}>
          <ListLink
            href="/cashflow/invoices?status=draft"
            label={formatCount("cashflow.draftCount", drafts)}
            detail={nothingSent ? undefined : t("cashflow.notSentYet")}
          />
        </ul>
      )}
    </section>
  );
}
