"use client";

import { useState } from "react";
import type { TradeNameInput } from "@backend/types/cashflow";
import { Field } from "@/app/cashflow/field";
import { FormButtons } from "@/app/cashflow/records-page";
import { Input } from "@/components/ui/input";
import type { CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";

export function TradeNameForm({
  initial,
  onSave,
  onCancel,
  loading,
}: {
  initial?: CashflowTradeName;
  onSave: (data: TradeNameInput) => void;
  onCancel: () => void;
  loading: boolean;
}) {
  const [displayName, setDisplayName] = useState(initial?.displayName ?? "");
  const [address, setAddress] = useState(initial?.address ?? "");
  const [iban, setIban] = useState(initial?.iban ?? "");
  const [kvkNumber, setKvkNumber] = useState(initial?.kvkNumber ?? "");
  const [vatNumber, setVatNumber] = useState(initial?.vatNumber ?? "");
  const [error, setError] = useState("");

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!displayName.trim()) { setError(t("Handelsnaam is verplicht.")); return; }
    setError("");
    onSave({ displayName: displayName.trim(), address: address.trim() || null, iban: iban.trim() || null, kvkNumber: kvkNumber.trim() || null, vatNumber: vatNumber.trim() || null });
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-4 p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
      <h2 className="text-sm font-semibold text-white">{initial?.id ? t("Handelsnaam bewerken") : t("Handelsnaam aanmaken")}</h2>
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <Field label={t("Handelsnaam")} error={error} className="sm:col-span-2">
          <Input value={displayName} onChange={e => setDisplayName(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("bijv. Mijn Bedrijf")} />
        </Field>
        <Field label={t("Adres")} className="sm:col-span-2">
          <Input value={address} onChange={e => setAddress(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Straatnaam 1, 1234 AB Stad")} />
        </Field>
        <Field label={t("IBAN")}>
          <Input value={iban} onChange={e => setIban(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("NL00 BANK 0000 0000 00")} />
        </Field>
        <Field label={t("KVK-nummer")}>
          <Input value={kvkNumber} onChange={e => setKvkNumber(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder="12345678" />
        </Field>
        <Field label={t("BTW-nummer")}>
          <Input value={vatNumber} onChange={e => setVatNumber(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder="NL000000000B01" />
        </Field>
      </div>
      <FormButtons busy={loading} saveLabel={loading ? t("Bezig met opslaan...") : t("Save")} cancelLabel={t("Annuleer")} onCancel={onCancel} />
    </form>
  );
}
