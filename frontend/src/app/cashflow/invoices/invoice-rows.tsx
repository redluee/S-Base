"use client";

import { isOpenInvoice } from "@backend/shared/cashflow";
import { Bell, Check, Download, Mail, Pencil, Trash2 } from "lucide-react";
import Link from "next/link";
import { Button } from "@/components/ui/button";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate, formatEuro } from "../cashflow-format";
import { RowMenu } from "../row-menu";
import { ROW, ROW_FOCUS, SECONDARY_BUTTON } from "../styles";
import { InvoiceStatusLabel } from "./invoice-status";
import { invoiceHref, invoiceMoment, statusDetail } from "./invoice-utils";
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
          "grid min-w-0 flex-1 grid-cols-[minmax(0,1fr)_auto] gap-x-4 gap-y-1.5 py-3 pl-4 text-sm md:grid-cols-[minmax(0,1fr)_7.5rem_10rem_6.5rem] md:items-center",
          ROW_FOCUS,
        )}
      >
        <span className="min-w-0">
          <span className="block font-medium text-foreground wrap-anywhere">{invoice.clientName}</span>
          {about && <span className="block text-muted-foreground wrap-anywhere">{about}</span>}
        </span>
        <span className="text-right font-medium text-foreground tabular-nums md:order-last">{formatEuro(invoice.total)}</span>
        <span className="text-muted-foreground tabular-nums">
          <span className="whitespace-nowrap md:block md:text-foreground">{invoice.invoiceNumber}</span>
          <span className="md:hidden"> · </span>
          <span className="whitespace-nowrap">{formatDate(invoiceMoment(invoice))}</span>
        </span>
        <span className="text-right md:text-left">
          <InvoiceStatusLabel status={invoice.status} />
          {detail && <span className="block text-muted-foreground md:pl-5.5">{detail}</span>}
        </span>
      </Link>
      <div className="hidden w-24 shrink-0 justify-end sm:flex">
        {open && (
          <Button
            variant="outline"
            aria-label={t("cashflow.markPaidOf", { number: invoice.invoiceNumber })}
            onClick={() => actions.askPaid(invoice)}
            className={cn(SECONDARY_BUTTON, "px-3")}
          >
            {t("Betaald")}
          </Button>
        )}
      </div>
      <RowMenu
        subject={invoice.invoiceNumber}
        items={[
          open && { icon: Check, label: t("Markeer als betaald"), onSelect: () => actions.askPaid(invoice) },
          invoice.status !== "paid" && {
            icon: overdue ? Bell : Mail,
            label: t(overdue ? "cashflow.sendReminder" : "Factuur e-mailen"),
            onSelect: () => actions.mail(invoice),
          },
          { icon: Download, label: t("PDF downloaden"), onSelect: () => actions.download(invoice) },
          { icon: Pencil, label: t("Bewerken"), href: `/cashflow/invoices/new?edit=${invoice.id}` },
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
