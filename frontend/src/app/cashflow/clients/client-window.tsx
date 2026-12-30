"use client";

import { DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm, MAX_PAYMENT_TERM_DAYS, MIN_PAYMENT_TERM_DAYS } from "@backend/shared/cashflow";
import { useState } from "react";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Disclosure } from "../disclosure";
import { AmountInput, Field, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { readRecipients } from "../recipients";
import { GROUP } from "../styles";
import { UploadField, type UploadedFile } from "../upload-field";
import { useSaving } from "../use-saving";
import { rateText, termText } from "./client-summary";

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
  // An invoice has no copy of the client's name and address, so an old one shows the new text as well.
  const onInvoices = client && client.invoiceCount > 0;
  const newName = onInvoices && values.name.trim() !== client.name;
  const newAddress = onInvoices && client.address !== null && values.address.trim() !== client.address;
  const rateAndTerm = [values.rate === "" ? t("cashflow.noRate") : rateText(values.rate), values.term !== "" && termText(values.term)]
    .filter(Boolean)
    .join(" · ");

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
      submitLabel={t(client ? "Opslaan" : "Klant toevoegen")}
      busy={saving}
      submitDisabled={uploading}
      error={error}
    >
      <div className="grid gap-4">
        <Field
          label={t("cashflow.name")}
          hint={newName && !newAddress ? t("cashflow.alsoOnInvoices") : undefined}
          error={checked && wrongName ? t("Klantnaam is verplicht.") : undefined}
        >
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
        <Field label={t("Adres")} optional hint={newAddress ? t("cashflow.alsoOnInvoices") : undefined}>
          <TextInput
            autoComplete="off"
            placeholder={t("Straatnaam 1, 1234 AB Stad")}
            value={values.address}
            onChange={(event) => change({ address: event.target.value })}
          />
        </Field>
      </div>
      <div className={cn(GROUP, "mt-5")}>
        <Disclosure
          header={(open) => (
            <span className="flex min-w-0 flex-1 flex-wrap items-baseline justify-between gap-x-3 text-sm">
              <span className="font-semibold text-fin-fg">{t("cashflow.rateAndTerm")}</span>
              {!open && <span className="text-fin-muted">{rateAndTerm}</span>}
            </span>
          )}
        >
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label={t("cashflow.hourlyRate")} optional>
              <AmountInput value={values.rate} onValue={(rate) => change({ rate })} unit={t("per uur")} className="pr-16" />
            </Field>
            <Field
              label={t("cashflow.paymentTerm")}
              hint={t("cashflow.paymentTermHint")}
              error={checked && wrongTerm ? t("cashflow.paymentTermInvalid") : undefined}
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
          </div>
        </Disclosure>
        <Disclosure label={t("KVK-nummer")} value={values.kvkNumber.trim()}>
          <Field label={t("KVK-nummer")} hideLabel>
            <TextInput
              inputMode="numeric"
              autoComplete="off"
              value={values.kvkNumber}
              onChange={(event) => change({ kvkNumber: event.target.value })}
            />
          </Field>
        </Disclosure>
        <Disclosure label={t("Contract")} value={uploading ? t("cashflow.uploading") : contract?.name}>
          <UploadField label={t("Contract")} kind="pdf" file={contract} onChange={setContract} onBusy={setUploading} hideLabel />
        </Disclosure>
      </div>
    </FormWindow>
  );
}
