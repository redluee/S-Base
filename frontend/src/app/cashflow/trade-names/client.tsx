"use client";

import { Building2, FileText, Trash2 } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { api, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { InUseWindow } from "../in-use-window";
import { ListRow, RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { EditButton, RecordWindow } from "../record-window";
import { PAGE } from "../styles";
import { useRecords } from "../use-records";
import { TradeNameWindow } from "./trade-name-window";

const invoicesOf = (tradeName: CashflowTradeName) => `/cashflow/invoices?q=${encodeURIComponent(tradeName.displayName)}`;

export function TradeNamesClient({ initialTradeNames }: { initialTradeNames: CashflowTradeName[] }) {
  const records = useRecords(initialTradeNames, (tradeName) => tradeName.displayName);
  const [kept, setKept] = useState<CashflowTradeName | null>(null);
  const { form, opened } = records;
  const tradeNames = [...records.items].sort((a, b) => a.displayName.localeCompare(b.displayName, "nl"));

  function askRemove(tradeName: CashflowTradeName) {
    if (tradeName.invoiceCount > 0) return setKept(tradeName);
    void records.askRemove(
      tradeName,
      { title: t("cashflow.deleteTitle", { name: tradeName.displayName }), description: t("cashflow.tradeNameInUse") },
      () => api.cashflow.tradeNames.delete(tradeName.id),
    );
  }

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Handelsnamen")}>
        <AddButton label={t("Nieuwe handelsnaam")} onClick={() => records.edit()} />
      </PageHeader>

      {tradeNames.length === 0 ? (
        <EmptyState icon={Building2} title={t("cashflow.noTradeNamesTitle")} text={t("cashflow.noTradeNamesText")} />
      ) : (
        <RowGroup label={t("Handelsnamen")} hideLabel>
          {tradeNames.map((tradeName) => (
            <ListRow
              key={tradeName.id}
              title={tradeName.displayName}
              meta={tradeName.iban ? formatCount("cashflow.invoiceCount", tradeName.invoiceCount) : t("cashflow.noIban")}
              metaTone={tradeName.iban ? "quiet" : "danger"}
              onOpen={() => records.open(tradeName)}
            />
          ))}
        </RowGroup>
      )}

      {opened && (
        <RecordWindow
          title={opened.displayName}
          onClose={records.closeOpened}
          facts={[
            { label: t("IBAN"), value: opened.iban || t("cashflow.noIban"), danger: !opened.iban },
            { label: t("Adres"), value: opened.address },
            { label: t("KVK-nummer"), value: opened.kvkNumber },
            { label: t("BTW-nummer"), value: opened.vatNumber },
          ]}
          actions={[
            opened.invoiceCount > 0 && {
              icon: FileText,
              label: t("Facturen"),
              detail: String(opened.invoiceCount),
              href: invoicesOf(opened),
            },
            { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => askRemove(opened) },
          ]}
          footer={<EditButton onClick={() => records.edit(opened)} />}
        />
      )}
      {form && <TradeNameWindow tradeName={form.item} onClose={records.close} onSaved={records.saved} />}
      {kept && (
        <InUseWindow
          title={t("cashflow.tradeNameStaysTitle", { name: kept.displayName })}
          text={t("cashflow.tradeNameStaysText", { invoices: formatCount("cashflow.invoiceCount", kept.invoiceCount) })}
          invoicesHref={invoicesOf(kept)}
          onClose={() => setKept(null)}
        />
      )}
    </ActionErrorScope>
  );
}
