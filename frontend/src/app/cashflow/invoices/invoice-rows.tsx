"use client";

import { isOpenInvoice } from "@backend/shared/cashflow";
import { Bell, Check, Download, Mail, Pencil, Send, Trash2, Undo2 } from "lucide-react";
import Link from "next/link";
import { Button } from "@/components/ui/button";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate, formatEuro } from "../cashflow-format";
import { RowMenu } from "../row-menu";
import { ROW, ROW_FOCUS, SECONDARY_BUTTON } from "../styles";
import { InvoiceStatusLabel } from "./invoice-status";
import { invoiceHref, invoiceMoment, mailLabel, statusDetail } from "./invoice-utils";
import type { InvoiceActions } from "./use-invoice-actions";

function InvoiceRow({ invoice, actions }: { invoice: CashflowInvoiceSummary; actions: InvoiceActions }) {
  const about = invoice.projectName || invoice.name;
  const detail = statusDetail(invoice);
  const open = isOpenInvoice(invoice.status);
  const overdue = invoice.status === "overdue";
  return (
    <li className={ROW}>
      <Link
        href={invoiceHref(invoice)}
        className={cn(
          "grid min-w-0 flex-1 grid-cols-[minmax(0,1fr)_auto] gap-x-4 gap-y-1.5 py-3 pl-4 text-sm lg:grid-cols-[minmax(0,1fr)_7.5rem_11.5rem_6.5rem] lg:items-center",
          ROW_FOCUS,
        )}
      >
        <span className="min-w-0">
          <span className="block font-medium text-foreground wrap-anywhere">{invoice.clientName}</span>
          {about && <span className="block text-muted-foreground wrap-anywhere">{about}</span>}
        </span>
        <span className="text-right font-medium text-foreground tabular-nums lg:order-last">{formatEuro(invoice.total)}</span>
        <span className="text-muted-foreground tabular-nums">
          <span className="whitespace-nowrap lg:block lg:text-foreground">{invoice.invoiceNumber}</span>
          <span className="lg:hidden"> · </span>
          <span className="whitespace-nowrap">{formatDate(invoiceMoment(invoice))}</span>
        </span>
        <span className="text-right lg:text-left">
          <InvoiceStatusLabel status={invoice.status} />
          {detail && <span className="block text-muted-foreground lg:pl-5.5">{detail}</span>}
          {overdue && invoice.remindedAt && (
            <span className="block text-muted-foreground lg:pl-5.5">
              {t("cashflow.remindedOn", { date: formatDate(invoice.remindedAt) })}
            </span>
          )}
        </span>
      </Link>
      <div className="hidden w-10 shrink-0 justify-end sm:flex pointer-coarse:w-11">
        {open && (
          <Button
            variant="outline"
            aria-label={t("cashflow.markPaidOf", { number: invoice.invoiceNumber })}
            title={t("Markeer als betaald")}
            onClick={() => actions.askPaid(invoice)}
            className={cn(SECONDARY_BUTTON, "w-9 px-0 pointer-coarse:w-11")}
          >
            <Check aria-hidden="true" />
          </Button>
        )}
      </div>
      <RowMenu
        subject={invoice.invoiceNumber}
        items={[
          open && { icon: Check, label: t("Markeer als betaald"), onSelect: () => actions.askPaid(invoice) },
          { icon: overdue ? Bell : Mail, label: mailLabel(invoice), onSelect: () => actions.mail(invoice) },
          invoice.status === "draft" && { icon: Send, label: t("cashflow.markSent"), onSelect: () => actions.markSent(invoice) },
          { icon: Download, label: t("PDF downloaden"), onSelect: () => actions.download(invoice) },
          { icon: Pencil, label: t("Bewerken"), href: `/cashflow/invoices/new?edit=${invoice.id}` },
          invoice.status === "paid" && { icon: Undo2, label: t("cashflow.markUnpaid"), onSelect: () => actions.markUnpaid(invoice) },
          { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => actions.remove(invoice) },
        ]}
      />
    </li>
  );
}

export function InvoiceRows({ invoices, actions, label }: {
  invoices: CashflowInvoiceSummary[];
  actions: InvoiceActions;
  label: string;
}) {
  return (
    <ul aria-label={label} className="divide-y divide-border">
      {invoices.map((invoice) => (
        <InvoiceRow key={invoice.id} invoice={invoice} actions={actions} />
      ))}
    </ul>
  );
}
