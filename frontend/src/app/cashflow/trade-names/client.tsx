"use client";

import { FileText, Hash, Landmark, MapPin, ReceiptText, Trash2 } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { api, type CashflowKorStatus, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { KorCard } from "../business/kor-card";
import { formatCount } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { SECTIONS } from "../hues";
import { IconTile, RowIcon } from "../icon-tile";
import { InUseWindow } from "../in-use-window";
import { ListRow, RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { EditButton, RecordWindow } from "../record-window";
import { COLUMNS, PAGE } from "../styles";
import { useRecords } from "../use-records";
import { TradeNameWindow } from "./trade-name-window";

const invoicesOf = (tradeName: CashflowTradeName) => `/cashflow/invoices?q=${encodeURIComponent(tradeName.displayName)}`;

/** The business itself: whether it uses the KOR, and the names its invoices are sent under. */
export function BusinessClient({ initialTradeNames, kor }: { initialTradeNames: CashflowTradeName[]; kor: CashflowKorStatus }) {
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
      <PageHeader title={t("cashflow.nav.business")} look={SECTIONS.business}>
        <AddButton label={t("Nieuwe handelsnaam")} onClick={() => records.edit()} />
      </PageHeader>

      <div className={cn(COLUMNS, "xl:grid-cols-2")}>
        <KorCard kor={kor} onError={records.actionError.report} />
        {tradeNames.length === 0 ? (
          <EmptyState {...SECTIONS.business} title={t("cashflow.noTradeNamesTitle")} text={t("cashflow.noTradeNamesText")} />
        ) : (
          <RowGroup label={t("Handelsnamen")}>
            {tradeNames.map((tradeName, index) => (
              <ListRow
                key={tradeName.id}
                lead={<RowIcon {...SECTIONS.business} />}
                index={index}
                title={tradeName.displayName}
                meta={tradeName.iban ?? t("cashflow.noIban")}
                metaTone={tradeName.iban ? "quiet" : "danger"}
                note={formatCount("cashflow.invoiceCount", tradeName.invoiceCount)}
                onOpen={() => records.open(tradeName)}
              />
            ))}
          </RowGroup>
        )}
      </div>

      {opened && (
        <RecordWindow
          title={opened.displayName}
          lead={<IconTile {...SECTIONS.business} size="lg" className="animate-cf-pop" />}
          onClose={records.closeOpened}
          facts={[
            { icon: Landmark, label: t("IBAN"), value: opened.iban || t("cashflow.noIban"), danger: !opened.iban },
            { icon: MapPin, label: t("Adres"), value: opened.address },
            { icon: Hash, label: t("KVK-nummer"), value: opened.kvkNumber },
            { icon: ReceiptText, label: t("BTW-nummer"), value: opened.vatNumber },
          ]}
          actions={[
            opened.invoiceCount > 0 && {
              icon: FileText,
              hue: "green",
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
