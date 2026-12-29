"use client";

import { useState } from "react";
import { api, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { Field, TextInput } from "../field";
import { FormWindow, focusFirstInvalid } from "../form-window";
import { useSaving } from "../use-saving";

export function TradeNameWindow({ tradeName, onClose, onSaved }: {
  tradeName?: CashflowTradeName;
  onClose: () => void;
  onSaved: (tradeName: CashflowTradeName) => void;
}) {
  const [values, setValues] = useState({
    displayName: tradeName?.displayName ?? "",
    address: tradeName?.address ?? "",
    iban: tradeName?.iban ?? "",
    kvkNumber: tradeName?.kvkNumber ?? "",
    vatNumber: tradeName?.vatNumber ?? "",
  });
  const [checked, setChecked] = useState(false);
  const { saving, error, run } = useSaving();
  const change = (part: Partial<typeof values>) => setValues((typed) => ({ ...typed, ...part }));
  const wrongName = !values.displayName.trim();

  function save() {
    setChecked(true);
    if (wrongName) return focusFirstInvalid();
    const input = {
      displayName: values.displayName.trim(),
      address: values.address.trim() || null,
      iban: values.iban.trim() || null,
      kvkNumber: values.kvkNumber.trim() || null,
      vatNumber: values.vatNumber.trim() || null,
    };
    void run(async () =>
      onSaved(tradeName ? await api.cashflow.tradeNames.update(tradeName.id, input) : await api.cashflow.tradeNames.create(input)),
    );
  }

  return (
    <FormWindow
      title={t(tradeName ? "Handelsnaam bewerken" : "Nieuwe handelsnaam")}
      onClose={onClose}
      onSubmit={save}
      submitLabel={t(tradeName ? "Opslaan" : "Handelsnaam aanmaken")}
      busy={saving}
      error={error}
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          label={t("cashflow.name")}
          className="sm:col-span-2"
          error={checked && wrongName ? t("Handelsnaam is verplicht.") : undefined}
        >
          <TextInput
            autoComplete="off"
            placeholder={t("bijv. Mijn Bedrijf")}
            value={values.displayName}
            onChange={(event) => change({ displayName: event.target.value })}
          />
        </Field>
        <Field label={t("Adres")} optional className="sm:col-span-2">
          <TextInput
            autoComplete="off"
            placeholder={t("Straatnaam 1, 1234 AB Stad")}
            value={values.address}
            onChange={(event) => change({ address: event.target.value })}
          />
        </Field>
        <Field label={t("IBAN")} hint={t("cashflow.ibanHint")} className="sm:col-span-2">
          <TextInput
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            placeholder={t("NL00 BANK 0000 0000 00")}
            value={values.iban}
            onChange={(event) => change({ iban: event.target.value })}
          />
        </Field>
        <Field label={t("KVK-nummer")} optional>
          <TextInput inputMode="numeric" autoComplete="off" value={values.kvkNumber} onChange={(event) => change({ kvkNumber: event.target.value })} />
        </Field>
        <Field label={t("BTW-nummer")} optional>
          <TextInput
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            value={values.vatNumber}
            onChange={(event) => change({ vatNumber: event.target.value })}
          />
        </Field>
      </div>
    </FormWindow>
  );
}
