"use client";

import { sumAmounts } from "@backend/shared/cashflow";
import { FileText, Plus, SearchX } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowClient, CashflowInvoiceSummary, CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { formatCount, formatEuro } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { SelectInput } from "../field";
import { CountTabs, FilterBar } from "../filter-bar";
import { PageHeader } from "../page-header";
import { CARD, PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { useUrlFilters } from "../use-url-filters";
import { InvoiceRows } from "./invoice-rows";
import {
  filterInvoices,
  INVOICE_FILTERS,
  matchesStatus,
  paidIn,
  sortInvoices,
  STATUS_FILTERS,
  yearOptions,
} from "./invoice-utils";
import { useInvoiceActions } from "./use-invoice-actions";

const STATUS_LABELS: Record<(typeof STATUS_FILTERS)[number], string> = {
  "": "Alle",
  open: "Openstaand",
  overdue: "Te laat",
  draft: "cashflow.drafts",
  paid: "Betaald",
};

const SORTS = [
  ["date", "desc", "cashflow.sort.newest"],
  ["date", "asc", "cashflow.sort.oldest"],
  ["dueDate", "asc", "cashflow.sort.dueFirst"],
  ["dueDate", "desc", "cashflow.sort.dueLast"],
  ["total", "desc", "cashflow.sort.highest"],
  ["total", "asc", "cashflow.sort.lowest"],
  ["client", "asc", "Klant (A - Z)"],
  ["client", "desc", "Klant (Z - A)"],
  ["number", "desc", "Factuurnummer (aflopend)"],
  ["number", "asc", "Factuurnummer (oplopend)"],
] as const;

const PAGE_SIZE = 50;

export function InvoicesClient({ initialInvoices, clients, projects }: {
  initialInvoices: CashflowInvoiceSummary[];
  clients: CashflowClient[];
  projects: CashflowProject[];
}) {
  const actionError = useActionError();
  const [invoices, setInvoices] = useServerState(initialInvoices);
  const { filters, set } = useUrlFilters(INVOICE_FILTERS);
  const [limit, setLimit] = useState(PAGE_SIZE);
  const { actions, windows } = useInvoiceActions({
    report: actionError.report,
    onChange: ({ id, status, datePaid, paymentDueDate, dateCreated, mailedAt, remindedAt }) =>
      setInvoices((current) =>
        current.map((inv) => (inv.id === id ? { ...inv, status, datePaid, paymentDueDate, dateCreated, mailedAt, remindedAt } : inv)),
      ),
    onRemoved: (id) => setInvoices((current) => current.filter((inv) => inv.id !== id)),
  });

  const status = filters.status === "sent" ? "open" : filters.status;
  const inScope = filterInvoices(invoices, filters);
  const found = sortInvoices(inScope.filter((inv) => matchesStatus(inv.status, status)), filters);
  const years = yearOptions(invoices, filters.year);
  const clientProjects = projects.filter((project) => !filters.clientId || project.clientId === Number(filters.clientId));
  const active = [filters.clientId, filters.projectId, filters.year].filter(Boolean).length;
  const clear = () => set({ q: "", clientId: "", projectId: "", year: "", status: "" });

  function chooseClient(clientId: string) {
    const project = projects.find((item) => item.id === Number(filters.projectId));
    const keepProject = !clientId || project?.clientId === Number(clientId);
    set({ clientId, projectId: keepProject ? filters.projectId : "" });
  }

  function chooseProject(projectId: string) {
    const project = projects.find((item) => item.id === Number(projectId));
    set({ projectId, clientId: project ? String(project.clientId) : filters.clientId });
  }

  return (
    <ActionErrorScope state={actionError} className={PAGE}>
      {windows}
      <PageHeader title={t("Facturen")}>
        <ButtonLink href="/cashflow/invoices/new" className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuwe factuur")}
        </ButtonLink>
      </PageHeader>

      {invoices.length === 0 ? (
        <EmptyState icon={FileText} title={t("cashflow.noInvoicesTitle")} text={t("cashflow.noInvoicesText")} />
      ) : (
        <>
          <div className="space-y-3">
            <CountTabs
              label={t("Status")}
              value={status}
              options={STATUS_FILTERS.map((value) => ({
                value,
                label: t(STATUS_LABELS[value]),
                count: inScope.filter((inv) => matchesStatus(inv.status, value)).length,
              }))}
              onChange={(value) => set({ status: value })}
            />
            <FilterBar
              query={filters.q}
              onQuery={(q) => set({ q }, { typing: true })}
              searchLabel={t("cashflow.searchInvoices")}
              active={active}
              onClear={clear}
            >
              <SelectInput
                aria-label={t("Klant")}
                value={filters.clientId}
                onChange={(event) => chooseClient(event.target.value)}
                className="sm:w-44"
              >
                <option value="">{t("Alle klanten")}</option>
                {clients.map((client) => (
                  <option key={client.id} value={client.id}>
                    {client.name}
                  </option>
                ))}
              </SelectInput>
              <SelectInput
                aria-label={t("Project")}
                value={filters.projectId}
                onChange={(event) => chooseProject(event.target.value)}
                className="sm:w-44"
              >
                <option value="">{t("Alle projecten")}</option>
                {clientProjects.map((project) => (
                  <option key={project.id} value={project.id}>
                    {project.name}
                  </option>
                ))}
              </SelectInput>
              <SelectInput
                aria-label={t("Jaar")}
                value={filters.year}
                onChange={(event) => set({ year: event.target.value })}
                className="sm:w-36"
              >
                <option value="">{t("Alle jaren")}</option>
                <optgroup label={t("cashflow.yearOfInvoice")}>
                  {years.dated.map((year) => (
                    <option key={year} value={year}>
                      {year}
                    </option>
                  ))}
                </optgroup>
                {years.paid.length > 0 && (
                  <optgroup label={t("cashflow.yearOfPayment")}>
                    {years.paid.map((year) => (
                      <option key={year} value={paidIn(year)}>
                        {t("cashflow.paidInYear", { year: String(year) })}
                      </option>
                    ))}
                  </optgroup>
                )}
              </SelectInput>
              <SelectInput
                aria-label={t("Sorteer op")}
                value={`${filters.sortBy}:${filters.sortOrder}`}
                onChange={(event) => {
                  const [sortBy, sortOrder] = event.target.value.split(":");
                  set({ sortBy, sortOrder });
                }}
                className="sm:w-52"
              >
                {SORTS.map(([by, order, label]) => (
                  <option key={label} value={`${by}:${order}`}>
                    {t(label)}
                  </option>
                ))}
              </SelectInput>
            </FilterBar>
          </div>

          <section className="space-y-2">
            <p role="status" className="text-sm text-muted-foreground tabular-nums">
              {formatCount("cashflow.invoiceCount", found.length)}
              {found.length > 0 && ` · ${formatEuro(sumAmounts(found.map((inv) => inv.total)))}`}
            </p>
            {found.length === 0 ? (
              <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
                <Button variant="outline" onClick={clear} className={SECONDARY_BUTTON}>
                  {t("Wis filters")}
                </Button>
              </EmptyState>
            ) : (
              <div className={`${CARD} overflow-hidden`}>
                <InvoiceRows invoices={found.slice(0, limit)} actions={actions} label={t("Facturen")} />
              </div>
            )}
            {found.length > limit && (
              <div className="flex justify-center pt-2">
                <Button variant="outline" onClick={() => setLimit(limit + PAGE_SIZE)} className={SECONDARY_BUTTON}>
                  {t("cashflow.showMore", { count: String(found.length - limit) })}
                </Button>
              </div>
            )}
          </section>
        </>
      )}
    </ActionErrorScope>
  );
}
