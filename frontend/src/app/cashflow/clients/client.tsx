"use client";

import { SearchX, Users } from "lucide-react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { ListRow, RowGroup } from "../list-row";
import { ListToolbar } from "../list-toolbar";
import { AddButton, PageHeader } from "../page-header";
import { matchesSearch } from "../search";
import { PAGE, SECONDARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { ClientRecord } from "./client-record";
import { clientSummary } from "./client-summary";
import { ClientWindow } from "./client-window";

const FILTERS = { q: "" };

export function ClientsClient({ initialClients }: { initialClients: CashflowClient[] }) {
  const records = useRecords(initialClients, (client) => client.name);
  const { filters, set } = useUrlFilters(FILTERS);
  const { items: clients, form, opened } = records;
  const found = clients
    .filter((client) => matchesSearch(filters.q, [client.name, client.email, client.address, client.kvkNumber]))
    .sort((a, b) => a.name.localeCompare(b.name, "nl"));
  const clearSearch = () => set(FILTERS);

  function askRemove(client: CashflowClient) {
    void records.askRemove(
      client,
      {
        title: t("cashflow.deleteTitle", { name: client.name }),
        description:
          client.projectCount > 0
            ? t("cashflow.clientProjectsGoToo", { projects: formatCount("cashflow.projectCount", client.projectCount) })
            : t("cashflow.clientIsEmpty"),
      },
      () => api.cashflow.clients.delete(client.id),
    );
  }

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Klanten")}>
        <AddButton label={t("Nieuwe klant")} onClick={() => records.edit()} />
      </PageHeader>

      {clients.length === 0 ? (
        <EmptyState icon={Users} title={t("cashflow.noClientsTitle")} text={t("cashflow.noClientsText")} />
      ) : (
        <>
          <ListToolbar
            query={filters.q}
            onQuery={(q) => set({ q }, { typing: true })}
            searchLabel={t("cashflow.searchClients")}
            count={clients.length}
            onClear={clearSearch}
            result={formatCount("cashflow.clientCount", found.length)}
          />
          {found.length === 0 ? (
            <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
              <Button variant="outline" onClick={clearSearch} className={SECONDARY_BUTTON}>
                {t("cashflow.clearSearch")}
              </Button>
            </EmptyState>
          ) : (
            <RowGroup label={t("Klanten")} hideLabel>
              {found.map((client) => (
                <ListRow key={client.id} title={client.name} {...clientSummary(client)} onOpen={() => records.open(client)} />
              ))}
            </RowGroup>
          )}
        </>
      )}

      {opened && (
        <ClientRecord client={opened} onClose={records.closeOpened} onEdit={() => records.edit(opened)} onRemove={() => askRemove(opened)} />
      )}
      {form && <ClientWindow client={form.item} onClose={records.close} onSaved={records.saved} />}
    </ActionErrorScope>
  );
}
