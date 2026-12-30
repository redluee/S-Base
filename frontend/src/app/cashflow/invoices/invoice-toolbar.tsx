"use client";

import { Calendar, FolderOpen, Users } from "lucide-react";
import type { CashflowClient, CashflowInvoiceSummary, CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { sortChoice } from "../filter-select";
import { ListToolbar } from "../list-toolbar";
import { type InvoiceFilters, paidIn, SORTS, sortOf, yearOptions } from "./invoice-utils";

function yearLabel(year: string): string {
  const paidYear = /^paid-(\d+)$/.exec(year)?.[1];
  return paidYear ? t("cashflow.paidInYear", { year: paidYear }) : year;
}

/** Search, the filters and the order of the invoice list. The status has its own panel. */
export function InvoiceToolbar({ filters, onChange, onClear, invoices, clients, projects, result }: {
  filters: InvoiceFilters;
  onChange: (change: Partial<InvoiceFilters>, options?: { typing: boolean }) => void;
  onClear: () => void;
  invoices: CashflowInvoiceSummary[];
  clients: CashflowClient[];
  projects: CashflowProject[];
  result: string;
}) {
  const { clientId, projectId, year } = filters;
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
      // The figures above the list say it.
      isResultShown={false}
      choices={[
        {
          icon: Users,
          label: t("Klant"),
          value: clientId,
          options: [{ value: "", label: t("Alle klanten") }, ...clients.map(({ id, name }) => ({ value: String(id), label: name }))],
          onChange: chooseClient,
          chip: clientId === "" ? undefined : (client?.name ?? t("Klant")),
          onClear: () => chooseClient(""),
        },
        {
          icon: FolderOpen,
          label: t("Project"),
          value: projectId,
          options: [{ value: "", label: t("Alle projecten") }, ...clientProjects.map(({ id, name }) => ({ value: String(id), label: name }))],
          onChange: chooseProject,
          chip: projectId === "" ? undefined : (project?.name ?? t("Project")),
          onClear: () => chooseProject(""),
        },
        {
          icon: Calendar,
          label: t("Jaar"),
          value: year,
          options: [
            { value: "", label: t("Alle jaren") },
            ...years.dated.map((item) => ({ value: String(item), label: String(item), group: t("cashflow.yearOfInvoice") })),
            ...years.paid.map((item) => ({ value: paidIn(item), label: yearLabel(paidIn(item)), group: t("cashflow.yearOfPayment") })),
          ],
          onChange: (value) => onChange({ year: value }),
          chip: year === "" ? undefined : yearLabel(year),
          onClear: () => onChange({ year: "" }),
        },
        sortChoice(
          String(SORTS.indexOf(sortOf(filters))),
          SORTS.map(({ label }, index) => ({ value: String(index), label: t(label) })),
          (index) => onChange({ sortBy: SORTS[Number(index)].by, sortOrder: SORTS[Number(index)].order }),
        ),
      ]}
    />
  );
}
