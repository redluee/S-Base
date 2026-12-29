"use client";

import { Building2, CreditCard, Hash, Pencil, Trash2 } from "lucide-react";
import { IconAction } from "@/app/cashflow/icon-action";
import { RecordsPage } from "@/app/cashflow/records-page";
import { useRecords } from "@/app/cashflow/use-records";
import { api, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { TradeNameForm } from "./trade-name-form";

export function TradeNamesClient({ initialItems }: { initialItems: CashflowTradeName[] }) {
  const records = useRecords(initialItems, api.cashflow.tradeNames, t("Deze handelsnaam verwijderen?"));
  const { items } = records;

  return (
    <RecordsPage
      icon={Building2}
      title={t("Handelsnamen")}
      subtitle={t("Jouw handelsnamen voor op facturen")}
      addLabel={t("Nieuwe handelsnaam")}
      onAdd={() => records.open("new")}
      formOpen={records.form !== null}
      empty={items.length === 0}
      emptyText={t("Geen handelsnamen gevonden.")}
      emptyAction={t("Maak je eerste handelsnaam aan")}
      error={records.error}
    >
      {records.dialog}
      {records.form === "new" && <TradeNameForm onSave={records.save} onCancel={records.close} loading={records.saving} />}
      {items.map((item) =>
        records.form === item.id ? (
          <TradeNameForm key={item.id} initial={item} onSave={records.save} onCancel={records.close} loading={records.saving} />
        ) : (
        <div key={item.id} className="flex items-start justify-between p-4 bg-zinc-900 border border-zinc-800 rounded-xl hover:border-zinc-700 transition-colors">
          <div className="min-w-0 space-y-1.5 wrap-anywhere">
            <p className="font-semibold text-white">{item.displayName}</p>
            {item.address && <p className="text-xs text-zinc-400">{item.address}</p>}
            <div className="flex flex-wrap gap-3">
              {item.iban && (
                <span className="flex items-center gap-1 text-xs text-zinc-500">
                  <CreditCard className="size-3" />{item.iban}
                </span>
              )}
              {item.kvkNumber && (
                <span className="flex items-center gap-1 text-xs text-zinc-500">
                  <Hash className="size-3" />KVK {item.kvkNumber}
                </span>
              )}
            </div>
          </div>
          <div className="flex shrink-0">
            <IconAction icon={Pencil} label={t("Bewerken")} subject={item.displayName} onClick={() => records.open(item.id)} />
            <IconAction icon={Trash2} label={t("Verwijderen")} subject={item.displayName} tone="danger" onClick={() => records.remove(item.id)} disabled={records.deletingId === item.id} />
          </div>
        </div>
        ),
      )}
    </RecordsPage>
  );
}
