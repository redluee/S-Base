"use client";

import { sumAmounts } from "@backend/shared/cashflow";
import { Hourglass, Timer, TrendingUp } from "lucide-react";
import { useListFlip } from "@/components/motion/use-list-flip";
import { ActionErrorScope } from "@/components/ui/action-error";
import { api, type CashflowClient, type CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount } from "../cashflow-format";
import { EmptyState, NoMatch } from "../empty-state";
import { sortChoice } from "../filter-select";
import { SECTIONS } from "../hues";
import { ClientAvatar } from "../icon-tile";
import { isWideScreen, useNarrowScreen } from "../invoices/use-wide-screen";
import { ListRow, RowGroup } from "../list-row";
import { ListToolbar } from "../list-toolbar";
import { AddButton, PageHeader } from "../page-header";
import { matchesSearch } from "../search";
import { Stat, StatPanel } from "../stat-panel";
import { COLUMNS, PAGE } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { averageDaysToPay, CLIENT_SORTS, clientSortOf, shareOf, sortClients } from "./client-figures";
import { ClientRecord } from "./client-record";
import { clientIncome, clientSummary } from "./client-summary";
import { ClientWindow } from "./client-window";

const FILTERS = { q: "", sort: "relevance", client: "" };

/** All clients in a few figures. Not for one client, whose own figures say the same. */
function AllClients({ clients }: { clients: CashflowClient[] }) {
  const active = clients.filter(({ stats }) => stats.chargedCount > 0);
  if (active.length < 2) return null;
  const days = averageDaysToPay(clients);
  return (
    <StatPanel band="clients" className={days === null ? "lg:grid-cols-3" : "lg:grid-cols-4"}>
      <Stat look={{ icon: TrendingUp, hue: "green" }} label={t("Omzet")} amount={sumAmounts(clients.map(({ stats }) => stats.income))} />
      <Stat look={{ icon: Hourglass, hue: "yellow" }} label={t("Openstaand")} amount={sumAmounts(clients.map(({ totalOpen }) => totalOpen))} />
      {days !== null && <Stat look={{ icon: Timer, hue: "cyan" }} label={t("cashflow.paysAfter")} value={formatCount("cashflow.dayCount", days)} />}
      <Stat look={SECTIONS.clients} label={t("cashflow.withInvoices")} value={formatCount("cashflow.clientCount", active.length)} />
    </StatPanel>
  );
}

export function ClientsClient({ initialClients, invoices }: { initialClients: CashflowClient[]; invoices: CashflowInvoiceSummary[] }) {
  const { filters, set } = useUrlFilters(FILTERS);
  const records = useRecords(initialClients, (client) => client.name, [
    Number(filters.client) || null,
    (id) => set({ client: id === null ? "" : String(id) }),
  ]);
  const isNarrow = useNarrowScreen();
  const { items: clients, form, opened } = records;
  const sort = clientSortOf(filters.sort);
  const found = sortClients(
    clients.filter((client) => matchesSearch(filters.q, [client.name, client.email, client.address, client.kvkNumber])),
    sort,
  );
  const { containerRef, trackRow } = useListFlip(found.map((client) => client.id));
  /** There is always one next to the list on a desktop: the chosen one, or else the first. */
  const besideList = found.find((client) => client.id === Number(filters.client)) ?? found[0];
  const clearSearch = () => set({ q: "" });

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

  function saved(client: CashflowClient) {
    records.saved(client);
    if (isWideScreen()) records.open(client);
  }

  const recordProps = (client: CashflowClient) => ({
    client,
    share: shareOf(client, clients),
    invoices,
    onEdit: () => records.edit(client),
    onRemove: () => askRemove(client),
  });

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Klanten")} look={SECTIONS.clients}>
        <AddButton label={t("Nieuwe klant")} onClick={() => records.edit()} />
      </PageHeader>

      {clients.length === 0 ? (
        <EmptyState {...SECTIONS.clients} title={t("cashflow.noClientsTitle")} text={t("cashflow.noClientsText")} />
      ) : (
        <>
          <AllClients clients={clients} />
          <div className={cn(COLUMNS, "xl:grid-cols-[minmax(0,23rem)_minmax(0,1fr)]")}>
            <div className="flex min-w-0 flex-col gap-3">
              <ListToolbar
                query={filters.q}
                onQuery={(q) => set({ q }, { typing: true })}
                searchLabel={t("cashflow.searchClients")}
                count={clients.length}
                onClear={clearSearch}
                result={formatCount("cashflow.clientCount", found.length)}
                sort={
                  clients.length > 1 &&
                  sortChoice(
                    sort,
                    CLIENT_SORTS.map((value) => ({ value, label: t(`cashflow.clientSort.${value}`) })),
                    (value) => set({ sort: value }),
                  )
                }
              />
              {found.length === 0 ? (
                <NoMatch onlySearched onClearSearch={clearSearch} onClear={clearSearch} />
              ) : (
                <div ref={containerRef}>
                  <RowGroup label={t("Klanten")} hideLabel>
                    {found.map((client, index) => (
                      <ListRow
                        key={client.id}
                        rowRef={(row) => trackRow(client.id, row)}
                        index={index}
                        lead={<ClientAvatar id={client.id} name={client.name} />}
                        title={client.name}
                        {...clientSummary(client)}
                        {...clientIncome(client)}
                        selected={client === besideList}
                        onOpen={() => records.open(client)}
                      />
                    ))}
                  </RowGroup>
                </div>
              )}
            </div>
            {besideList && (
              <aside key={besideList.id} aria-label={besideList.name} className="animate-cf-row max-xl:hidden">
                <ClientRecord {...recordProps(besideList)} />
              </aside>
            )}
          </div>
        </>
      )}

      {opened && isNarrow && <ClientRecord {...recordProps(opened)} onClose={records.closeOpened} />}
      {form && <ClientWindow client={form.item} onClose={records.close} onSaved={saved} />}
    </ActionErrorScope>
  );
}
