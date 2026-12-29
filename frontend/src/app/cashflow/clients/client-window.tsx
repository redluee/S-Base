"use client";

import { DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm, MAX_PAYMENT_TERM_DAYS, MIN_PAYMENT_TERM_DAYS } from "@backend/shared/cashflow";
import { useState } from "react";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { AmountInput, Field, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { readRecipients } from "../recipients";
import { UploadField, type UploadedFile } from "../upload-field";
import { useSaving } from "../use-saving";

/** Adds or changes a client, on the page with clients and from inside an invoice or a project. */
export function ClientWindow({ client, name = "", onClose, onSaved }: {
  client?: CashflowClient;
  /** What was searched for, when the client did not exist yet. */
  name?: string;
  onClose: () => void;
  onSaved: (client: CashflowClient) => void;
}) {
  const [values, setValues] = useState({
    name: client?.name ?? name,
    email: client?.email ?? "",
    address: client?.address ?? "",
    kvkNumber: client?.kvkNumber ?? "",
    rate: client?.standardRate ?? ("" as number | ""),
    term: (client?.paymentTermDays ?? DEFAULT_PAYMENT_TERM_DAYS) as number | "",
  });
  const [contract, setContract] = useState<UploadedFile | null>(
    client?.contractPdfPath ? { path: client.contractPdfPath, name: client.contractPdfName || t("Contract.pdf") } : null,
  );
  const [uploading, setUploading] = useState(false);
  const [checked, setChecked] = useState(false);
  const { saving, error, run } = useSaving();
  const change = (part: Partial<typeof values>) => setValues((typed) => ({ ...typed, ...part }));

  const wrongName = !values.name.trim();
  const wrongEmail = values.email.trim() !== "" && readRecipients(values.email) === null;
  const wrongTerm = values.term === "" || !isValidPaymentTerm(values.term);

  function save() {
    setChecked(true);
    if (wrongName || wrongEmail || values.term === "" || wrongTerm) return;
    const paymentTermDays = values.term;
    const input = {
      name: values.name.trim(),
      email: values.email.trim() || null,
      address: values.address.trim() || null,
      kvkNumber: values.kvkNumber.trim() || null,
      standardRate: values.rate === "" ? null : values.rate,
      paymentTermDays,
      contractPdfPath: contract?.path ?? null,
      contractPdfName: contract?.name ?? null,
    };
    void run(async () =>
      onSaved(client ? await api.cashflow.clients.update(client.id, input) : await api.cashflow.clients.create(input)),
    );
  }

  return (
    <FormWindow
      title={t(client ? "Klant bewerken" : "Nieuwe klant")}
      onClose={onClose}
      onSubmit={save}
      submitLabel={t(client ? "Opslaan" : "Klant aanmaken")}
      busy={saving}
      submitDisabled={uploading}
      error={error}
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label={t("cashflow.name")} className="sm:col-span-2" error={checked && wrongName ? t("Klantnaam is verplicht.") : undefined}>
          <TextInput
            autoComplete="off"
            placeholder={t("Bedrijfsnaam of naam")}
            value={values.name}
            onChange={(event) => change({ name: event.target.value })}
          />
        </Field>
        <Field
          label={t("cashflow.email")}
          optional
          hint={t("cashflow.emailHint")}
          error={checked && wrongEmail ? t("Vul een geldig e-mailadres in") : undefined}
          className="sm:col-span-2"
        >
          <TextInput
            inputMode="email"
            autoCapitalize="none"
            spellCheck={false}
            autoComplete="off"
            placeholder={t("naam@bedrijf.nl")}
            value={values.email}
            onChange={(event) => change({ email: event.target.value })}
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
        <Field label={t("KVK-nummer")} optional>
          <TextInput inputMode="numeric" autoComplete="off" value={values.kvkNumber} onChange={(event) => change({ kvkNumber: event.target.value })} />
        </Field>
        <Field label={t("cashflow.hourlyRate")} optional>
          <AmountInput value={values.rate} onValue={(rate) => change({ rate })} unit={t("per uur")} className="pr-16" />
        </Field>
        <Field
          label={t("cashflow.paymentTerm")}
          hint={t("cashflow.paymentTermHint")}
          error={checked && wrongTerm ? t("cashflow.paymentTermInvalid") : undefined}
          className="sm:col-span-2"
        >
          <TextInput
            type="number"
            inputMode="numeric"
            min={MIN_PAYMENT_TERM_DAYS}
            max={MAX_PAYMENT_TERM_DAYS}
            value={values.term}
            onChange={(event) => change({ term: event.target.value === "" ? "" : Number(event.target.value) })}
          />
        </Field>
        <div className="sm:col-span-2">
          <UploadField
            label={t("Contract")}
            kind="pdf"
            file={contract}
            onChange={setContract}
            onBusy={setUploading}
          />
        </div>
      </div>
    </FormWindow>
  );
}
