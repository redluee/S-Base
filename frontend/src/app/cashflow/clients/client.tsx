"use client";

import { useState } from "react";
import { CalendarClock, Euro, Eye, FileText, Hash, Mail, MapPin, Pencil, Trash2, Users } from "lucide-react";
import { DocumentModal } from "@/app/cashflow/document-modal";
import { IconAction } from "@/app/cashflow/icon-action";
import { RecordsPage } from "@/app/cashflow/records-page";
import { useRecords } from "@/app/cashflow/use-records";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { ClientForm } from "./client-form";

export function ClientsClient({ initialItems }: { initialItems: CashflowClient[] }) {
  const records = useRecords(initialItems, api.cashflow.clients, t("Deze klant verwijderen?"));
  const [viewing, setViewing] = useState<CashflowClient | null>(null);
  const { items } = records;

  return (
    <RecordsPage
      icon={Users}
      title={t("Klanten")}
      subtitle={t(items.length === 1 ? "cashflow.clientCountOne" : "cashflow.clientCount", { count: String(items.length) })}
      addLabel={t("Nieuwe klant")}
      onAdd={() => records.open("new")}
      formOpen={records.form !== null}
      empty={items.length === 0}
      emptyText={t("Geen klanten gevonden.")}
      emptyAction={t("Maak je eerste klant aan")}
      error={records.error}
    >
      {records.dialog}
      {records.form === "new" && <ClientForm onSave={records.save} onCancel={records.close} loading={records.saving} />}
      {items.map((item) =>
        records.form === item.id ? (
          <ClientForm key={item.id} initial={item} onSave={records.save} onCancel={records.close} loading={records.saving} />
        ) : (
        <div key={item.id} className="flex items-start justify-between p-4 bg-zinc-900 border border-zinc-800 rounded-xl hover:border-zinc-700 transition-colors gap-4">
          <div className="space-y-2.5 min-w-0 flex-1">
            <div className="flex items-center gap-2 flex-wrap">
              <p className="font-semibold text-white truncate">{item.name}</p>
              {item.contractPdfPath && (
                <button
                  type="button"
                  onClick={() => setViewing(item)}
                  className="relative inline-flex items-center gap-1.5 px-2 py-0.5 rounded-md bg-blue-500/10 after:absolute after:inset-x-0 after:-inset-y-3 hover:bg-blue-500/20 text-blue-400 border border-blue-500/30 text-xs font-medium transition-colors cursor-pointer"
                  title={t("Contract bekijken")}
                >
                  <FileText className="size-3 shrink-0" />
                  <span className="truncate max-w-[160px]">
                    {item.contractPdfName || t("Contract")}
                  </span>
                  <Eye className="size-2.5 text-blue-300 shrink-0" />
                </button>
              )}
            </div>
            <div className="flex flex-wrap gap-3 wrap-anywhere">
              {item.email && (
                <span className="flex items-center gap-1 text-xs text-zinc-400">
                  <Mail className="size-3" />{item.email}
                </span>
              )}
              {item.address && (
                <span className="flex items-center gap-1 text-xs text-zinc-500">
                  <MapPin className="size-3" />{item.address}
                </span>
              )}
              {item.kvkNumber && (
                <span className="flex items-center gap-1 text-xs text-zinc-500">
                  <Hash className="size-3" />KVK {item.kvkNumber}
                </span>
              )}
              <span className="flex items-center gap-1 text-xs text-zinc-500">
                <CalendarClock className="size-3" />{t("cashflow.paymentTermDays", { days: String(item.paymentTermDays) })}
              </span>
              {item.standardRate && (
                <span className="flex items-center gap-1 text-xs text-blue-400">
                  <Euro className="size-3" />{t("cashflow.ratePerHour", { rate: String(item.standardRate) })}
                </span>
              )}
            </div>
          </div>
          <div className="flex shrink-0 items-center">
            <IconAction icon={Pencil} label={t("Bewerken")} subject={item.name} onClick={() => records.open(item.id)} />
            <IconAction icon={Trash2} label={t("Verwijderen")} subject={item.name} tone="danger" onClick={() => records.remove(item.id)} disabled={records.deletingId === item.id} />
          </div>
        </div>
        ),
      )}
      {viewing?.contractPdfPath && (
        <DocumentModal
          title={`${viewing.name} — ${t("Contract details")}`}
          path={viewing.contractPdfPath}
          fileName={viewing.contractPdfName || t("Contract.pdf")}
          onClose={() => setViewing(null)}
        />
      )}
    </RecordsPage>
  );
}
