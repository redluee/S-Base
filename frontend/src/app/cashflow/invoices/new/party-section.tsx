"use client";

import { Plus } from "lucide-react";
import { useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ClientAutocomplete } from "../../client-autocomplete";
import { ClientWindow } from "../../clients/client-window";
import { Field, SelectInput, TextInput } from "../../field";
import { CARD, SECTION_TITLE, TEXT_BUTTON } from "../../styles";
import { TradeNameWindow } from "../../trade-names/trade-name-window";
import type { InvoiceForm } from "./use-invoice-form";

/** Who the invoice is for, what it is about and who sends it. */
export function PartySection({ form }: { form: InvoiceForm }) {
  const { values, set, projects, errors } = form;
  const [newClient, setNewClient] = useState<string | null>(null);
  const [newTradeName, setNewTradeName] = useState(false);
  const project = projects.find((item) => item.id === values.projectId);
  return (
    <section aria-labelledby="invoice-party" className={cn(CARD, "space-y-4 p-4 sm:p-5")}>
      <h2 id="invoice-party" className={SECTION_TITLE}>
        {t("cashflow.partyTitle")}
      </h2>
      <div className="grid items-start gap-4 sm:grid-cols-2">
        <Field label={t("Klant")} error={errors.clientId}>
          <ClientAutocomplete
            clients={form.clients}
            selectedClientId={values.clientId}
            onSelectClient={form.chooseClient}
            onCreate={setNewClient}
          />
        </Field>
        <Field label={t("Project")} optional>
          <SelectInput value={values.projectId} onChange={(event) => form.chooseProject(Number(event.target.value) || "")}>
            <option value="">{t("cashflow.noProject")}</option>
            {projects.map((item) => (
              <option key={item.id} value={item.id}>
                {values.clientId ? item.name : `${item.name} (${item.clientName})`}
              </option>
            ))}
          </SelectInput>
        </Field>
        {!project && (
          <Field label={t("cashflow.subject")} optional hint={t("cashflow.subjectHint")}>
            <TextInput
              placeholder={t("cashflow.subjectExample")}
              value={values.name}
              onChange={(event) => set({ name: event.target.value })}
            />
          </Field>
        )}
        <div>
          <Field label={t("cashflow.sender")} hint={values.tradeNameId ? undefined : t("cashflow.senderHint")}>
            <SelectInput value={values.tradeNameId} onChange={(event) => set({ tradeNameId: Number(event.target.value) || "" })}>
              <option value="">{t("cashflow.noTradeName")}</option>
              {form.tradeNames.map((tradeName) => (
                <option key={tradeName.id} value={tradeName.id}>
                  {tradeName.displayName}
                </option>
              ))}
            </SelectInput>
          </Field>
          {!values.tradeNameId && (
            <button type="button" onClick={() => setNewTradeName(true)} className={cn(TEXT_BUTTON, "mt-1 -ml-2")}>
              <Plus className="size-4" aria-hidden="true" />
              {t("Nieuwe handelsnaam")}
            </button>
          )}
        </div>
      </div>
      {newClient !== null && (
        <ClientWindow
          name={newClient}
          onClose={() => setNewClient(null)}
          onSaved={(client) => {
            setNewClient(null);
            form.clientCreated(client);
          }}
        />
      )}
      {newTradeName && (
        <TradeNameWindow
          onClose={() => setNewTradeName(false)}
          onSaved={(tradeName) => {
            setNewTradeName(false);
            form.tradeNameCreated(tradeName);
          }}
        />
      )}
    </section>
  );
}
