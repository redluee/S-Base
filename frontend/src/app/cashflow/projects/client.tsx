"use client";

import { FilePlus, FileText, FolderOpen, Pencil, Plus, SearchX, Trash2 } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowClient, type CashflowProject, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { formatCount, formatEuro } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { SelectInput } from "../field";
import { FilterBar } from "../filter-bar";
import { PageHeader } from "../page-header";
import { RecordList, RecordRow } from "../record-row";
import { matchesSearch } from "../search";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { DeleteProjectWindow } from "./delete-project-window";
import { ProjectWindow } from "./project-window";

const FILTERS = { q: "", clientId: "" };

export function ProjectsClient({ initialProjects, clients: initialClients, tradeNames }: {
  initialProjects: CashflowProject[];
  clients: CashflowClient[];
  tradeNames: CashflowTradeName[];
}) {
  const records = useRecords(initialProjects, (project) => project.name);
  const [clients, setClients] = useServerState(initialClients);
  const { filters, set } = useUrlFilters(FILTERS);
  const [deleting, setDeleting] = useState<CashflowProject | null>(null);
  const { items: projects, form } = records;

  const found = projects
    .filter((project) => !filters.clientId || project.clientId === Number(filters.clientId))
    .filter((project) =>
      matchesSearch(filters.q, [project.name, project.clientName, project.location, project.description, project.tradeNameDisplay]),
    )
    .sort((a, b) => b.id - a.id);
  const clear = () => set(FILTERS);

  function askRemove(project: CashflowProject) {
    if (project.invoiceCount > 0) return setDeleting(project);
    void records.askRemove(project, { title: t("cashflow.deleteTitle", { name: project.name }), description: t("cashflow.projectIsEmpty") }, () =>
      api.cashflow.projects.delete(project.id),
    );
  }

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Projecten")}>
        <Button onClick={() => records.edit()} className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuw project")}
        </Button>
      </PageHeader>

      {projects.length === 0 ? (
        <EmptyState icon={FolderOpen} title={t("cashflow.noProjectsTitle")} text={t("cashflow.noProjectsText")} />
      ) : (
        <>
          <FilterBar
            query={filters.q}
            onQuery={(q) => set({ q }, { typing: true })}
            searchLabel={t("cashflow.searchProjects")}
            active={filters.clientId ? 1 : 0}
            onClear={clear}
          >
            <SelectInput
              aria-label={t("Klant")}
              value={filters.clientId}
              onChange={(event) => set({ clientId: event.target.value })}
              className="sm:w-56"
            >
              <option value="">{t("Alle klanten")}</option>
              {clients.map((client) => (
                <option key={client.id} value={client.id}>
                  {client.name}
                </option>
              ))}
            </SelectInput>
          </FilterBar>
          <section className="space-y-2">
            <p role="status" className="text-sm text-muted-foreground">
              {formatCount("cashflow.projectCount", found.length)}
            </p>
            {found.length === 0 ? (
              <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
                <Button variant="outline" onClick={clear} className={SECONDARY_BUTTON}>
                  {t("Wis filters")}
                </Button>
              </EmptyState>
            ) : (
              <RecordList label={t("Projecten")}>
                {found.map((project) => (
                  <RecordRow
                    key={project.id}
                    title={project.name}
                    details={[
                      [project.clientName, project.location, project.tradeNameDisplay],
                      [project.description],
                      [
                        formatCount("cashflow.invoiceCount", project.invoiceCount),
                        project.totalOpen !== 0 && t("cashflow.stillOpen", { total: formatEuro(project.totalOpen) }),
                      ],
                    ]}
                    value={project.invoiceCount > 0 ? formatEuro(project.totalBilled) : undefined}
                    valueNote={t("cashflow.paid")}
                    shortcut={
                      project.invoiceCount > 0
                        ? {
                            icon: FileText,
                            label: t("cashflow.showInvoicesOf", { name: project.name }),
                            href: `/cashflow/invoices?projectId=${project.id}`,
                          }
                        : null
                    }
                    onOpen={() => records.edit(project)}
                    menu={[
                      { icon: FilePlus, label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?projectId=${project.id}` },
                      project.invoiceCount > 0 && {
                        icon: FileText,
                        label: t("cashflow.showInvoices"),
                        href: `/cashflow/invoices?projectId=${project.id}`,
                      },
                      { icon: Pencil, label: t("Bewerken"), onSelect: () => records.edit(project) },
                      { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => askRemove(project) },
                    ]}
                  />
                ))}
              </RecordList>
            )}
          </section>
        </>
      )}

      {form && (
        <ProjectWindow
          project={form.item}
          clientId={Number(filters.clientId) || undefined}
          clients={clients}
          tradeNames={tradeNames}
          onClose={records.close}
          onSaved={records.saved}
          onClientCreated={(client) => setClients((current) => [...current, client])}
        />
      )}
      {deleting && (
        <DeleteProjectWindow
          project={deleting}
          onClose={() => setDeleting(null)}
          onDelete={async (withInvoices) => {
            await records.remove(deleting, () => api.cashflow.projects.delete(deleting.id, withInvoices));
            setDeleting(null);
          }}
        />
      )}
    </ActionErrorScope>
  );
}
