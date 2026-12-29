"use client";

import type { CashflowClient, CashflowInvoiceSummary, CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { Field, SelectInput } from "../field";
import { ChoiceChips, ListToolbar } from "../list-toolbar";
import { type InvoiceFilters, matchesStatus, paidIn, SORTS, sortOf, STATUS_FILTERS, statusOf, yearOptions } from "./invoice-utils";

const STATUS_LABELS: Record<(typeof STATUS_FILTERS)[number], string> = {
  "": "Alle",
  open: "Openstaand",
  overdue: "Te laat",
  draft: "cashflow.drafts",
  paid: "Betaald",
};

function yearLabel(year: string): string {
  const paidYear = /^paid-(\d+)$/.exec(year)?.[1];
  return paidYear ? t("cashflow.paidInYear", { year: paidYear }) : year;
}

/** Search, the filters and the order of the invoice list. */
export function InvoiceToolbar({ filters, onChange, onClear, invoices, inScope, clients, projects, result }: {
  filters: InvoiceFilters;
  onChange: (change: Partial<InvoiceFilters>, options?: { typing: boolean }) => void;
  onClear: () => void;
  invoices: CashflowInvoiceSummary[];
  /** What the filters leave over, whatever its status. */
  inScope: CashflowInvoiceSummary[];
  clients: CashflowClient[];
  projects: CashflowProject[];
  result: string;
}) {
  const { clientId, projectId, year } = filters;
  const status = statusOf(filters);
  const sort = sortOf(filters);
  const years = yearOptions(invoices, year);
  const client = clients.find((item) => item.id === Number(clientId));
  const project = projects.find((item) => item.id === Number(projectId));
  const clientProjects = projects.filter((item) => !clientId || item.clientId === Number(clientId));

  function chooseClient(chosen: string) {
    const keepProject = !chosen || project?.clientId === Number(chosen);
    onChange({ clientId: chosen, projectId: keepProject ? projectId : "" });
  }

  function chooseProject(chosen: string) {
    const owner = projects.find((item) => item.id === Number(chosen))?.clientId;
    onChange({ projectId: chosen, clientId: owner ? String(owner) : clientId });
  }

  return (
    <ListToolbar
      query={filters.q}
      onQuery={(q) => onChange({ q }, { typing: true })}
      searchLabel={t("cashflow.searchInvoices")}
      count={invoices.length}
      onClear={onClear}
      result={result}
      chips={[
        status !== "" && { label: t(STATUS_LABELS[status]), onRemove: () => onChange({ status: "" }) },
        clientId !== "" && { label: client?.name ?? t("Klant"), onRemove: () => chooseClient("") },
        projectId !== "" && { label: project?.name ?? t("Project"), onRemove: () => chooseProject("") },
        year !== "" && { label: yearLabel(year), onRemove: () => onChange({ year: "" }) },
        sort !== SORTS[0] && { label: t(sort.label), onRemove: () => onChange({ sortBy: SORTS[0].by, sortOrder: SORTS[0].order }) },
      ]}
    >
      <ChoiceChips
        label={t("Status")}
        value={status}
        options={STATUS_FILTERS.map((value) => ({
          value,
          label: t(STATUS_LABELS[value]),
          count: inScope.filter((inv) => matchesStatus(inv.status, value)).length,
        }))}
        onChange={(value) => onChange({ status: value })}
      />
      <Field label={t("Klant")}>
        <SelectInput value={clientId} onChange={(event) => chooseClient(event.target.value)}>
          <option value="">{t("Alle klanten")}</option>
          {clients.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </SelectInput>
      </Field>
      <Field label={t("Project")}>
        <SelectInput value={projectId} onChange={(event) => chooseProject(event.target.value)}>
          <option value="">{t("Alle projecten")}</option>
          {clientProjects.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </SelectInput>
      </Field>
      <Field label={t("Jaar")}>
        <SelectInput value={year} onChange={(event) => onChange({ year: event.target.value })}>
          <option value="">{t("Alle jaren")}</option>
          <optgroup label={t("cashflow.yearOfInvoice")}>
            {years.dated.map((item) => (
              <option key={item} value={item}>
                {item}
              </option>
            ))}
          </optgroup>
          {years.paid.length > 0 && (
            <optgroup label={t("cashflow.yearOfPayment")}>
              {years.paid.map((item) => (
                <option key={item} value={paidIn(item)}>
                  {yearLabel(paidIn(item))}
                </option>
              ))}
            </optgroup>
          )}
        </SelectInput>
      </Field>
      <Field label={t("Sorteer op")}>
        <SelectInput
          value={SORTS.indexOf(sort)}
          onChange={(event) => {
            const { by, order } = SORTS[Number(event.target.value)];
            onChange({ sortBy: by, sortOrder: order });
          }}
        >
          {SORTS.map((item, index) => (
            <option key={item.label} value={index}>
              {t(item.label)}
            </option>
          ))}
        </SelectInput>
      </Field>
    </ListToolbar>
  );
}
