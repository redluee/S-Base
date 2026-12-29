"use client";

import { sumAmounts } from "@backend/shared/cashflow";
import { ArrowRight } from "lucide-react";
import Link from "next/link";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount, formatEuro } from "../cashflow-format";
import { InvoiceRow } from "../invoices/invoice-rows";
import { openInvoices } from "../invoices/invoice-utils";
import type { InvoiceActions } from "../invoices/use-invoice-actions";
import { CARD, ROW_FOCUS, SECTION_TITLE } from "../styles";

const SHOWN = 5;

function FooterLink({ href, label, detail }: { href: string; label: string; detail?: string }) {
  return (
    <div className="border-t border-border">
      <Link
        href={href}
        className={cn(
          "flex min-h-11 items-center gap-2 px-4 py-2 text-sm font-medium text-foreground transition-colors hover:bg-secondary/40",
          ROW_FOCUS,
        )}
      >
        <span className="min-w-0 flex-1">
          {label}
          {detail && <span className="font-normal text-muted-foreground"> · {detail}</span>}
        </span>
        <ArrowRight className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
      </Link>
    </div>
  );
}

/** The invoices that still have to be paid, whatever year they are from, and the ones that still have to be sent. */
export function ToReceive({ invoices }: { invoices: CashflowInvoiceSummary[]; actions: InvoiceActions }) {
  const open = openInvoices(invoices);
  const drafts = invoices.filter((invoice) => invoice.status === "draft");
  const overdue = open.filter((invoice) => invoice.status === "overdue").length;
  const total = (list: CashflowInvoiceSummary[]) => formatEuro(sumAmounts(list.map((invoice) => invoice.total)));
  return (
    <section aria-labelledby="to-receive" className={cn(CARD, "overflow-hidden")}>
      <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 px-4 pt-4 pb-3">
        <h2 id="to-receive" className={SECTION_TITLE}>
          {t("cashflow.toReceive")}
        </h2>
        <p className="text-sm text-muted-foreground">
          <span className="text-base font-semibold text-foreground tabular-nums">{total(open)}</span>
          {" · "}
          {formatCount("cashflow.invoiceCount", open.length)}
          {overdue > 0 && <span className="font-medium text-destructive"> · {formatCount("cashflow.overdueCount", overdue)}</span>}
        </p>
      </div>
      {open.length > 0 ? (
        <ul aria-label={t("cashflow.toReceive")} className="divide-y divide-border border-t border-border">
          {open.slice(0, SHOWN).map((invoice) => (
            <InvoiceRow key={invoice.id} invoice={invoice} />
          ))}
        </ul>
      ) : (
        <p className="px-4 pb-4 text-sm text-muted-foreground">{t("cashflow.allPaid")}</p>
      )}
      {open.length > SHOWN && (
        <FooterLink href="/cashflow/invoices?status=open" label={t("cashflow.showAllOpen", { count: String(open.length) })} />
      )}
      {drafts.length > 0 && (
        <FooterLink
          href="/cashflow/invoices?status=draft"
          label={formatCount("cashflow.draftCount", drafts.length)}
          detail={t("cashflow.notSentYet", { total: total(drafts) })}
        />
      )}
    </section>
  );
}
