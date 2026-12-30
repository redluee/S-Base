"use client";

import { useRef } from "react";
import { Button } from "@/components/ui/button";
import type { CashflowClient, CashflowInvoiceSummary, CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount, formatEuro, formatMonth } from "../cashflow-format";
import { EmptyState, NoMatch } from "../empty-state";
import { SECTIONS } from "../hues";
import { RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { PAGE, SECONDARY_BUTTON } from "../styles";
import { useUrlFilters } from "../use-url-filters";
import { InvoiceRow } from "./invoice-rows";
import { InvoiceToolbar } from "./invoice-toolbar";
import { StatusPanel } from "./status-panel";
import {
  filterInvoices,
  INVOICE_FILTERS,
  type InvoiceFilters,
  invoiceGroups,
  matchesStatus,
  PAGE_SIZE,
  type RowDate,
  rowsInView,
  sortInvoices,
  sortOf,
  statusOf,
  invoiceTotal,
} from "./invoice-utils";

const totalOf = (invoices: CashflowInvoiceSummary[]) => formatEuro(invoiceTotal(invoices));
const rowsOf = (invoices: CashflowInvoiceSummary[], rowDate: RowDate) =>
  invoices.map((inv, index) => <InvoiceRow key={inv.id} invoice={inv} rowDate={rowDate} index={index} isWide />);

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
      <PageHeader title={t("Facturen")} look={SECTIONS.invoices}>
        <AddButton label={t("Nieuwe factuur")} href="/cashflow/invoices/new" />
      </PageHeader>

      {invoices.length === 0 ? (
        <EmptyState {...SECTIONS.invoices} title={t("cashflow.noInvoicesTitle")} text={t("cashflow.noInvoicesText")} />
      ) : (
        <>
          <StatusPanel invoices={inScope} chosen={status} onChoose={(chosen) => set({ status: chosen, show: "" })} />
          <InvoiceToolbar
            filters={filters}
            onChange={(change, options) => set({ ...change, show: "" }, options)}
            onClear={() => set({ ...INVOICE_FILTERS, status: filters.status })}
            invoices={invoices}
            clients={clients}
            projects={projects}
            result={[formatCount("cashflow.invoiceCount", found.length), found.length > 0 && totalOf(found)].filter(Boolean).join(" · ")}
          />
          {found.length === 0 ? (
            <NoMatch
              onlySearched={!filters.clientId && !filters.projectId && !filters.year && !filters.status}
              onClearSearch={() => showInstead({ ...filters, q: "" })}
              onClear={() => showInstead(INVOICE_FILTERS)}
            />
          ) : (
            <div ref={list} key={status} className="flex flex-col gap-6">
              {sort.by === "date" ? (
                invoiceGroups(found, shown).map(({ month, total, invoices: inGroup }) => (
                  <RowGroup key={month} label={month ? formatMonth(month) : t("cashflow.drafts")} total={formatEuro(total)}>
                    {rowsOf(inGroup, month ? "inMonth" : "draft")}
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
