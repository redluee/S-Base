"use client";

import { sumAmounts } from "@backend/shared/cashflow";
import { FileText, SearchX } from "lucide-react";
import { useRef } from "react";
import { Button } from "@/components/ui/button";
import type { CashflowClient, CashflowInvoiceSummary, CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { Attention } from "../attention";
import { formatCount, formatEuro, formatMonth } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { PAGE, SECONDARY_BUTTON } from "../styles";
import { useUrlFilters } from "../use-url-filters";
import { InvoiceRow } from "./invoice-rows";
import { InvoiceToolbar } from "./invoice-toolbar";
import {
  filterInvoices,
  INVOICE_FILTERS,
  type InvoiceFilters,
  invoiceMonths,
  matchesStatus,
  PAGE_SIZE,
  type RowDate,
  rowsInView,
  sortInvoices,
  sortOf,
  statusOf,
} from "./invoice-utils";

const totalOf = (invoices: CashflowInvoiceSummary[]) => formatEuro(sumAmounts(invoices.map((inv) => inv.total)));
const rowsOf = (invoices: CashflowInvoiceSummary[], rowDate: RowDate) =>
  invoices.map((inv) => <InvoiceRow key={inv.id} invoice={inv} rowDate={rowDate} />);

export function InvoicesClient({ initialInvoices: invoices, clients, projects }: {
  initialInvoices: CashflowInvoiceSummary[];
  clients: CashflowClient[];
  projects: CashflowProject[];
}) {
  const { filters, set } = useUrlFilters(INVOICE_FILTERS);
  const list = useRef<HTMLDivElement>(null);
  const status = statusOf(filters);
  const sort = sortOf(filters);
  const shown = rowsInView(filters.show);

  const inScope = filterInvoices(invoices, filters);
  const found = sortInvoices(
    inScope.filter((inv) => matchesStatus(inv.status, status)),
    { sortBy: sort.by, sortOrder: sort.order },
  );
  const overdue = invoices.filter((inv) => inv.status === "overdue");
  const left = found.length - shown;

  /** The button that was pressed can be gone after it, so the focus goes on to a row. */
  function focusRow(index: number) {
    requestAnimationFrame(() => list.current?.querySelectorAll("a")[index]?.focus({ preventScroll: true }));
  }

  function showInstead(other: InvoiceFilters) {
    set(other);
    focusRow(0);
  }

  function showMore() {
    set({ show: String(shown + PAGE_SIZE) });
    focusRow(shown);
  }

  return (
    <div className={PAGE}>
      <PageHeader title={t("Facturen")}>
        <AddButton label={t("Nieuwe factuur")} href="/cashflow/invoices/new" />
      </PageHeader>

      {invoices.length === 0 ? (
        <EmptyState icon={FileText} title={t("cashflow.noInvoicesTitle")} text={t("cashflow.noInvoicesText")} />
      ) : (
        <>
          {overdue.length > 0 && status !== "overdue" && (
            <Attention onOpen={() => showInstead({ ...INVOICE_FILTERS, status: "overdue" })}>
              {formatCount("cashflow.overdueAttention", overdue.length, { total: totalOf(overdue) })}
            </Attention>
          )}
          <InvoiceToolbar
            filters={filters}
            onChange={(change, options) => set({ ...change, show: "" }, options)}
            onClear={() => set(INVOICE_FILTERS)}
            invoices={invoices}
            inScope={inScope}
            clients={clients}
            projects={projects}
            result={[formatCount("cashflow.invoiceCount", found.length), found.length > 0 && totalOf(found)].filter(Boolean).join(" · ")}
          />
          {found.length === 0 ? (
            <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
              <Button variant="outline" onClick={() => showInstead(INVOICE_FILTERS)} className={SECONDARY_BUTTON}>
                {t("Wis filters")}
              </Button>
            </EmptyState>
          ) : (
            <div ref={list} className="flex flex-col gap-6">
              {sort.by === "date" ? (
                invoiceMonths(found, shown).map(({ month, total, invoices: inMonth }) => (
                  <RowGroup key={month} label={formatMonth(month)} total={formatEuro(total)}>
                    {rowsOf(inMonth, "inMonth")}
                  </RowGroup>
                ))
              ) : (
                <RowGroup label={t("Facturen")} hideLabel>
                  {rowsOf(found.slice(0, shown), sort.by === "dueDate" ? "due" : "invoice")}
                </RowGroup>
              )}
            </div>
          )}
          {left > 0 && (
            <Button variant="outline" onClick={showMore} className={`${SECONDARY_BUTTON} self-center`}>
              {t("cashflow.showMore", { count: String(Math.min(left, PAGE_SIZE)) })}
            </Button>
          )}
        </>
      )}
    </div>
  );
}
