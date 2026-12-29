"use client";

import { FilePlus, FileText, FolderOpen, Mail, Pencil, Plus, ScrollText, SearchX, Trash2, Users } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount, formatEuro } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import { EmptyState } from "../empty-state";
import { InfoWindow } from "../form-window";
import { PageHeader } from "../page-header";
import { RecordList, RecordRow } from "../record-row";
import { matchesSearch } from "../search";
import { SearchField } from "../search-field";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { ClientWindow } from "./client-window";

const FILTERS = { q: "" };

function rateText({ standardRate }: CashflowClient): string {
  return standardRate === null ? t("cashflow.noRate") : `${formatEuro(standardRate)} ${t("per uur")}`;
}

export function ClientsClient({ initialClients }: { initialClients: CashflowClient[] }) {
  const router = useRouter();
  const records = useRecords(initialClients, (client) => client.name);
  const { filters, set } = useUrlFilters(FILTERS);
  const [contract, setContract] = useState<CashflowClient | null>(null);
  const [kept, setKept] = useState<CashflowClient | null>(null);
  const { items: clients, form } = records;
  const found = clients
    .filter((client) => matchesSearch(filters.q, [client.name, client.email, client.address, client.kvkNumber]))
    .sort((a, b) => a.name.localeCompare(b.name, "nl"));

  function askRemove(client: CashflowClient) {
    if (client.invoiceCount > 0) return setKept(client);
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
        <Button onClick={() => records.edit()} className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuwe klant")}
        </Button>
      </PageHeader>

      {clients.length === 0 ? (
        <EmptyState icon={Users} title={t("cashflow.noClientsTitle")} text={t("cashflow.noClientsText")} />
      ) : (
        <>
          <SearchField value={filters.q} onChange={(q) => set({ q }, { typing: true })} label={t("cashflow.searchClients")} />
          <section className="space-y-2">
            <p role="status" className="text-sm text-muted-foreground">
              {formatCount("cashflow.clientCount", found.length)}
            </p>
            {found.length === 0 ? (
              <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
                <Button variant="outline" onClick={() => set(FILTERS)} className={SECONDARY_BUTTON}>
                  {t("cashflow.clearSearch")}
                </Button>
              </EmptyState>
            ) : (
              <RecordList label={t("Klanten")}>
                {found.map((client) => (
                  <RecordRow
                    key={client.id}
                    title={client.name}
                    details={[
                      [client.email, client.address],
                      [
                        rateText(client),
                        t("cashflow.paysWithin", { days: formatCount("cashflow.dayCount", client.paymentTermDays) }),
                        client.kvkNumber && `KVK ${client.kvkNumber}`,
                      ],
                      [
                        formatCount("cashflow.invoiceCount", client.invoiceCount),
                        client.projectCount > 0 && formatCount("cashflow.projectCount", client.projectCount),
                        client.contractPdfPath && t("Contract"),
                      ],
                    ]}
                    onOpen={() => records.edit(client)}
                    menu={[
                      { icon: FilePlus, label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?clientId=${client.id}` },
                      client.invoiceCount > 0 && {
                        icon: FileText,
                        label: t("cashflow.showInvoices"),
                        href: `/cashflow/invoices?clientId=${client.id}`,
                      },
                      client.projectCount > 0 && {
                        icon: FolderOpen,
                        label: t("cashflow.showProjects"),
                        href: `/cashflow/projects?clientId=${client.id}`,
                      },
                      client.contractPdfPath && {
                        icon: ScrollText,
                        label: t("Contract bekijken"),
                        onSelect: () => setContract(client),
                      },
                      client.email && {
                        icon: Mail,
                        label: t("cashflow.writeMail"),
                        onSelect: () => window.location.assign(`mailto:${client.email}`),
                      },
                      { icon: Pencil, label: t("Bewerken"), onSelect: () => records.edit(client) },
                      { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => askRemove(client) },
                    ]}
                  />
                ))}
              </RecordList>
            )}
          </section>
        </>
      )}

      {form && <ClientWindow client={form.item} onClose={records.close} onSaved={records.saved} />}
      {contract?.contractPdfPath && (
        <DocumentWindow
          title={contract.name}
          path={contract.contractPdfPath}
          fileName={contract.contractPdfName || t("Contract.pdf")}
          onClose={() => setContract(null)}
        />
      )}
      {kept && (
        <InfoWindow
          title={t("cashflow.clientStaysTitle", { name: kept.name })}
          onClose={() => setKept(null)}
          footer={
            <>
              <Button variant="outline" onClick={() => setKept(null)} className={SECONDARY_BUTTON}>
                {t("Sluiten")}
              </Button>
              <Button onClick={() => router.push(`/cashflow/invoices?clientId=${kept.id}`)} className={PRIMARY_BUTTON}>
                {t("cashflow.showInvoices")}
              </Button>
            </>
          }
        >
          <p className="text-sm text-muted-foreground">
            {t("cashflow.clientStaysText", { invoices: formatCount("cashflow.invoiceCount", kept.invoiceCount) })}
          </p>
        </InfoWindow>
      )}
    </ActionErrorScope>
  );
}
