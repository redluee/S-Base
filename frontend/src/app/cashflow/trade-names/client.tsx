"use client";

import { Building2, FileText, Pencil, Plus, Trash2 } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { InUseWindow } from "../in-use-window";
import { PageHeader } from "../page-header";
import { RecordList, RecordRow } from "../record-row";
import { PAGE, PRIMARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { TradeNameWindow } from "./trade-name-window";

const invoicesOf = (tradeName: CashflowTradeName) => `/cashflow/invoices?q=${encodeURIComponent(tradeName.displayName)}`;

export function TradeNamesClient({ initialTradeNames }: { initialTradeNames: CashflowTradeName[] }) {
  const records = useRecords(initialTradeNames, (tradeName) => tradeName.displayName);
  const [kept, setKept] = useState<CashflowTradeName | null>(null);
  const { form } = records;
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
                [formatCount("cashflow.invoiceCount", tradeName.invoiceCount)],
              ]}
              shortcut={
                tradeName.invoiceCount > 0
                  ? {
                      icon: FileText,
                      label: t("cashflow.showInvoicesOf", { name: tradeName.displayName }),
                      href: invoicesOf(tradeName),
                    }
                  : null
              }
              onOpen={() => records.edit(tradeName)}
              menu={[
                tradeName.invoiceCount > 0 && { icon: FileText, label: t("cashflow.showInvoices"), href: invoicesOf(tradeName) },
                { icon: Pencil, label: t("Bewerken"), onSelect: () => records.edit(tradeName) },
                { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => askRemove(tradeName) },
              ]}
            />
          ))}
        </RecordList>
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
