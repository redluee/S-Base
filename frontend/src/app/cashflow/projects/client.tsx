"use client";

import { Users } from "lucide-react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { api, type CashflowClient, type CashflowProject, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { formatCount, formatEuro } from "../cashflow-format";
import { EmptyState, NoMatch } from "../empty-state";
import { SECTIONS } from "../hues";
import { ClientAvatar } from "../icon-tile";
import { ListRow, RowGroup } from "../list-row";
import { ListToolbar } from "../list-toolbar";
import { AddButton, PageHeader } from "../page-header";
import { matchesSearch } from "../search";
import { PAGE } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { projectOwing } from "./project-owing";
import { ProjectRecord } from "./project-record";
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
  const { items: projects, form, opened } = records;
  const client = clients.find((item) => item.id === Number(filters.clientId));

  const found = projects
    .filter((project) => !filters.clientId || project.clientId === Number(filters.clientId))
    .filter((project) =>
      matchesSearch(filters.q, [project.name, project.clientName, project.location, project.description, project.tradeNameDisplay]),
    )
    .sort((a, b) => b.id - a.id);
  const clear = () => set(FILTERS);

  const askRemove = (project: CashflowProject) =>
    void records.askRemove(project, { title: t("cashflow.deleteTitle", { name: project.name }), description: t("cashflow.projectIsEmpty") }, () =>
      api.cashflow.projects.delete(project.id),
    );

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Projecten")} look={SECTIONS.projects}>
        <AddButton label={t("Nieuw project")} onClick={() => records.edit()} />
      </PageHeader>

      {projects.length === 0 ? (
        <EmptyState {...SECTIONS.projects} title={t("cashflow.noProjectsTitle")} text={t("cashflow.noProjectsText")} />
      ) : (
        <>
          <ListToolbar
            query={filters.q}
            onQuery={(q) => set({ q }, { typing: true })}
            searchLabel={t("cashflow.searchProjects")}
            count={projects.length}
            onClear={clear}
            result={formatCount("cashflow.projectCount", found.length)}
            choices={[
              {
                icon: Users,
                label: t("Klant"),
                value: filters.clientId,
                options: [{ value: "", label: t("Alle klanten") }, ...clients.map(({ id, name }) => ({ value: String(id), label: name }))],
                onChange: (clientId) => set({ clientId }),
                chip: filters.clientId === "" ? undefined : (client?.name ?? t("Klant")),
                onClear: () => set({ clientId: "" }),
              },
            ]}
          />
          {found.length === 0 ? (
            <NoMatch onlySearched={!filters.clientId} onClearSearch={() => set({ q: "" })} onClear={clear} />
          ) : (
            <RowGroup label={t("Projecten")} hideLabel>
              {found.map((project, index) => (
                <ListRow
                  key={project.id}
                  lead={<ClientAvatar id={project.clientId} name={project.clientName} />}
                  index={index}
                  title={project.name}
                  meta={project.clientName}
                  wide={{
                    meta: [project.clientName, project.location].filter(Boolean).join(" · "),
                    columns: [
                      { key: "invoices", text: project.invoiceCount === 0 ? "" : formatCount("cashflow.invoiceCount", project.invoiceCount), width: "w-22" },
                      { key: "paid", text: project.totalBilled === 0 ? "" : t("cashflow.amountPaid", { total: formatEuro(project.totalBilled) }), width: "w-36" },
                    ],
                  }}
                  {...projectOwing(project)}
                  onOpen={() => records.open(project)}
                />
              ))}
            </RowGroup>
          )}
        </>
      )}

      {opened && (
        <ProjectRecord
          key={opened.id}
          project={opened}
          onClose={records.closeOpened}
          onEdit={() => records.edit(opened)}
          onAskRemove={() => askRemove(opened)}
          onRemove={(withInvoices) => records.remove(opened, () => api.cashflow.projects.delete(opened.id, withInvoices))}
        />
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
    </ActionErrorScope>
  );
}
