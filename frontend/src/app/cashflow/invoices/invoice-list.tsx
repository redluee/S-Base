"use client";

import Link from "next/link";
import { t } from "@/lib/lang";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { Check, Pencil, Trash2, Eye } from "lucide-react";
import { CashflowPDFButton } from "@/app/cashflow/cashflow-pdf";
import { invoiceHref, statusConfig, SortHeaderIcon, type SortField, type SortOrder } from "./invoice-utils";
import { formatDate, formatEuro } from "../cashflow-format";
import { IconAction } from "@/app/cashflow/icon-action";

export function InvoiceList({
  sorted,
  sortBy,
  sortOrder,
  markingPaid,
  deleting,
  handleHeaderSort,
  handleMarkPaid,
  handleDelete,
}: {
  sorted: CashflowInvoiceSummary[];
  sortBy: SortField;
  sortOrder: SortOrder;
  markingPaid: number | null;
  deleting: number | null;
  handleHeaderSort: (field: SortField) => void;
  handleMarkPaid: (id: number) => void;
  handleDelete: (id: number) => void;
}) {
  return (
    <div className="space-y-2">
      <div className="hidden sm:grid sm:grid-cols-[160px_1.5fr_1fr_1fr_110px_165px] gap-4 px-4 pb-2 text-[10px] font-semibold text-zinc-500 uppercase tracking-wider select-none">
        <button
          type="button"
          onClick={() => handleHeaderSort("number")}
          className={`max-sm:min-h-11 flex items-center gap-1 hover:text-zinc-300 transition-colors text-left cursor-pointer group ${sortBy === "number" ? "text-blue-400 font-bold" : ""}`}
        >
          <span>{t("Nummer")}</span>
          <SortHeaderIcon field="number" sortBy={sortBy} sortOrder={sortOrder} />
        </button>
        <button
          type="button"
          onClick={() => handleHeaderSort("client")}
          className={`max-sm:min-h-11 flex items-center gap-1 hover:text-zinc-300 transition-colors text-left cursor-pointer group ${sortBy === "client" ? "text-blue-400 font-bold" : ""}`}
        >
          <span>{t("Klant / Project")}</span>
          <SortHeaderIcon field="client" sortBy={sortBy} sortOrder={sortOrder} />
        </button>
        <button
          type="button"
          onClick={() => handleHeaderSort("date")}
          className={`max-sm:min-h-11 flex items-center gap-1 hover:text-zinc-300 transition-colors text-left cursor-pointer group ${sortBy === "date" ? "text-blue-400 font-bold" : ""}`}
        >
          <span>{t("Datum")}</span>
          <SortHeaderIcon field="date" sortBy={sortBy} sortOrder={sortOrder} />
        </button>
        <button
          type="button"
          onClick={() => handleHeaderSort("dueDate")}
          className={`max-sm:min-h-11 flex items-center gap-1 hover:text-zinc-300 transition-colors text-left cursor-pointer group ${sortBy === "dueDate" ? "text-blue-400 font-bold" : ""}`}
        >
          <span>{t("Vervaldatum")}</span>
          <SortHeaderIcon field="dueDate" sortBy={sortBy} sortOrder={sortOrder} />
        </button>
        <button
          type="button"
          onClick={() => handleHeaderSort("total")}
          className={`max-sm:min-h-11 flex items-center justify-end gap-1 hover:text-zinc-300 transition-colors text-right cursor-pointer group ${sortBy === "total" ? "text-blue-400 font-bold" : ""}`}
        >
          <span>{t("Totaal")}</span>
          <SortHeaderIcon field="total" sortBy={sortBy} sortOrder={sortOrder} />
        </button>
        <div className="text-right">{t("Acties")}</div>
      </div>

      {sorted.map(inv => {
        const cfg = statusConfig[inv.status];
        const StatusIcon = cfg.icon;
        const isOverdue = inv.status === "overdue";

        return (
          <div key={inv.id}>
            <div
              className={`relative hidden sm:grid sm:grid-cols-[160px_1.5fr_1fr_1fr_110px_175px] gap-4 items-center px-4 py-3 bg-zinc-900 border rounded-xl transition-colors ${
                isOverdue ? "border-rose-500/30 hover:border-rose-500/50" : "border-zinc-800 hover:border-zinc-700"
              }`}
            >
              <div className="flex items-center gap-2 min-w-0">
                <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md border text-[10px] leading-none font-medium tracking-wide shrink-0 ${cfg.color}`}>
                  <StatusIcon className="size-2.5" />
                  {cfg.label}
                </span>
                <Link
                  href={invoiceHref(inv)}
                  className="text-xs font-mono font-bold text-white hover:text-blue-400 transition-colors shrink-0 after:absolute after:inset-0 after:rounded-xl focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-brand"
                >
                  {inv.invoiceNumber}
                </Link>
              </div>

              <div className="min-w-0">
                <p className="text-sm font-medium text-white truncate" title={inv.clientName}>{inv.clientName}</p>
                {inv.projectName ? (
                  <p className="text-xs text-zinc-400 truncate" title={inv.projectName}>{inv.projectName}</p>
                ) : inv.name ? (
                  <p className="text-xs text-zinc-400 truncate font-italic" title={inv.name}>{inv.name}</p>
                ) : (
                  <p className="text-xs text-zinc-400">—</p>
                )}
              </div>

              <div className="min-w-0">
                <p className="text-xs text-zinc-300">{formatDate(inv.dateCreated)}</p>
                {inv.tradeNameDisplay && (
                  <p className="text-xs text-zinc-500 truncate" title={inv.tradeNameDisplay}>{inv.tradeNameDisplay}</p>
                )}
              </div>

              <div>
                <p className={`text-xs ${isOverdue ? "text-rose-400 font-semibold" : "text-zinc-300"}`}>
                  {formatDate(inv.paymentDueDate)}
                </p>
              </div>

              <div className="text-right">
                <p className="text-sm font-bold text-white">{formatEuro(inv.total)}</p>
              </div>

              <div className="relative z-10 flex items-center justify-end">
                {inv.status !== "paid" && (
                  <IconAction
                    icon={Check}
                    label={t("Markeer als betaald")}
                    subject={inv.invoiceNumber}
                    tone="positive"
                    onClick={() => handleMarkPaid(inv.id)}
                    disabled={markingPaid === inv.id}
                  />
                )}
                <InvoiceActions invoice={inv} deleting={deleting === inv.id} onDelete={() => handleDelete(inv.id)} />
              </div>
            </div>

            <div
              className={`relative sm:hidden p-4 bg-zinc-900 border rounded-xl space-y-3 hover:border-zinc-700 transition-colors ${
                isOverdue ? "border-rose-500/30 hover:border-rose-500/50" : "border-zinc-800"
              }`}
            >
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md border text-[10px] leading-none font-medium ${cfg.color}`}>
                    <StatusIcon className="size-2.5" />
                    {cfg.label}
                  </span>
                  <Link
                    href={invoiceHref(inv)}
                    className="text-xs font-mono font-bold text-white hover:text-blue-400 after:absolute after:inset-0 after:rounded-xl focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-brand"
                  >
                    {inv.invoiceNumber}
                  </Link>
                </div>
                <span className="text-base font-bold text-white">{formatEuro(inv.total)}</span>
              </div>

              <div className="text-xs space-y-1 pt-2 border-t border-zinc-800/80">
                <div className="flex justify-between">
                  <span className="text-zinc-500">{t("Klant")}:</span>
                  <span className="text-white font-medium">{inv.clientName}</span>
                </div>
                {inv.projectName && (
                  <div className="flex justify-between">
                    <span className="text-zinc-500">{t("Project")}:</span>
                    <span className="text-zinc-400">{inv.projectName}</span>
                  </div>
                )}
                <div className="flex justify-between">
                  <span className="text-zinc-500">{t("Datum")}:</span>
                  <span className="text-zinc-400">{formatDate(inv.dateCreated)}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-zinc-500">{t("Vervaldatum")}:</span>
                  <span className={isOverdue ? "text-rose-400 font-semibold" : "text-zinc-400"}>
                    {formatDate(inv.paymentDueDate)}
                  </span>
                </div>
              </div>

              <div className="relative z-10 flex flex-wrap items-center justify-end gap-x-2 border-t border-zinc-800/80 pt-2">
                {inv.status !== "paid" && (
                  <button
                    onClick={() => handleMarkPaid(inv.id)}
                    disabled={markingPaid === inv.id}
                    className="mr-auto flex min-h-11 cursor-pointer items-center gap-1 rounded-lg border border-brand/20 bg-brand/10 px-2.5 text-xs text-brand transition-colors hover:bg-brand/20 disabled:opacity-50"
                  >
                    <Check className="size-3.5" /> {t("Markeer als betaald")}
                  </button>
                )}
                <div className="flex items-center">
                  <InvoiceActions
                    invoice={inv}
                    deleting={deleting === inv.id}
                    onDelete={() => handleDelete(inv.id)}
                    withoutCardTarget
                  />
                </div>
              </div>
            </div>
          </div>
        );
      })}
    </div>
  );
}

/** On a phone the whole card is a link, so the action that opens the same page can go. */
function InvoiceActions({ invoice, deleting, onDelete, withoutCardTarget = false }: {
  invoice: CashflowInvoiceSummary;
  deleting: boolean;
  onDelete: () => void;
  withoutCardTarget?: boolean;
}) {
  const subject = invoice.invoiceNumber;
  const viewHref = `/cashflow/invoices/${invoice.id}`;
  const showView = !withoutCardTarget || invoiceHref(invoice) !== viewHref;
  const showEdit = !withoutCardTarget || invoiceHref(invoice) === viewHref;
  return (
    <>
      {showView && <IconAction icon={Eye} label={t("Details bekijken")} subject={subject} tone="view" href={viewHref} />}
      {showEdit && (
        <IconAction icon={Pencil} label={t("Factuur bewerken")} subject={subject} href={`/cashflow/invoices/new?edit=${invoice.id}`} />
      )}
      <CashflowPDFButton invoiceId={invoice.id} iconOnly />
      <IconAction icon={Trash2} label={t("Verwijderen")} subject={subject} tone="danger" onClick={onDelete} disabled={deleting} />
    </>
  );
}
