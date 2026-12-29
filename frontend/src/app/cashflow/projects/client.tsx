"use client";

import { FolderOpen, SearchX } from "lucide-react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowClient, type CashflowProject, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { formatCount } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { Field, SelectInput } from "../field";
import { ListRow, RowGroup } from "../list-row";
import { ListToolbar } from "../list-toolbar";
import { AddButton, PageHeader } from "../page-header";
import { matchesSearch } from "../search";
import { PAGE, SECONDARY_BUTTON } from "../styles";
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
      <PageHeader title={t("Projecten")}>
        <AddButton label={t("Nieuw project")} onClick={() => records.edit()} />
      </PageHeader>

      {projects.length === 0 ? (
        <EmptyState icon={FolderOpen} title={t("cashflow.noProjectsTitle")} text={t("cashflow.noProjectsText")} />
      ) : (
        <>
          <ListToolbar
            query={filters.q}
            onQuery={(q) => set({ q }, { typing: true })}
            searchLabel={t("cashflow.searchProjects")}
            count={projects.length}
            onClear={clear}
            result={formatCount("cashflow.projectCount", found.length)}
            chips={[filters.clientId !== "" && { label: client?.name ?? t("Klant"), onRemove: () => set({ clientId: "" }) }]}
          >
            <Field label={t("Klant")}>
              <SelectInput value={filters.clientId} onChange={(event) => set({ clientId: event.target.value })}>
                <option value="">{t("Alle klanten")}</option>
                {clients.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.name}
                  </option>
                ))}
              </SelectInput>
            </Field>
          </ListToolbar>
          {found.length === 0 ? (
            <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
              <Button variant="outline" onClick={clear} className={SECONDARY_BUTTON}>
                {t("Wis filters")}
              </Button>
            </EmptyState>
          ) : (
            <RowGroup label={t("Projecten")} hideLabel>
              {found.map((project) => (
                <ListRow
                  key={project.id}
                  title={project.name}
                  meta={project.clientName}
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
