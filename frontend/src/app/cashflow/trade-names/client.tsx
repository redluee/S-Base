"use client";

import { Building2, Pencil, Plus, Trash2 } from "lucide-react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { EmptyState } from "../empty-state";
import { PageHeader } from "../page-header";
import { RecordList, RecordRow } from "../record-row";
import { PAGE, PRIMARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { TradeNameWindow } from "./trade-name-window";

export function TradeNamesClient({ initialTradeNames }: { initialTradeNames: CashflowTradeName[] }) {
  const records = useRecords(initialTradeNames, (tradeName) => tradeName.displayName);
  const { form } = records;
  const tradeNames = [...records.items].sort((a, b) => a.displayName.localeCompare(b.displayName, "nl"));

  const askRemove = (tradeName: CashflowTradeName) =>
    void records.askRemove(
      tradeName,
      { title: t("cashflow.deleteTitle", { name: tradeName.displayName }), description: t("cashflow.tradeNameInUse") },
      () => api.cashflow.tradeNames.delete(tradeName.id),
    );

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Handelsnamen")} subtitle={t("cashflow.tradeNamesText")}>
        <Button onClick={() => records.edit()} className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuwe handelsnaam")}
        </Button>
      </PageHeader>

      {tradeNames.length === 0 ? (
        <EmptyState icon={Building2} title={t("cashflow.noTradeNamesTitle")} text={t("cashflow.noTradeNamesText")} />
      ) : (
        <RecordList label={t("Handelsnamen")}>
          {tradeNames.map((tradeName) => (
            <RecordRow
              key={tradeName.id}
              title={tradeName.displayName}
              details={[
                [tradeName.address],
                [tradeName.iban || t("cashflow.noIban")],
                [tradeName.kvkNumber && `KVK ${tradeName.kvkNumber}`, tradeName.vatNumber && `BTW ${tradeName.vatNumber}`],
              ]}
              onOpen={() => records.edit(tradeName)}
              menu={[
                { icon: Pencil, label: t("Bewerken"), onSelect: () => records.edit(tradeName) },
                { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => askRemove(tradeName) },
              ]}
            />
          ))}
        </RecordList>
      )}

      {form && <TradeNameWindow tradeName={form.item} onClose={records.close} onSaved={records.saved} />}
    </ActionErrorScope>
  );
}
