"use client";

import { useState } from "react";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ClientAutocomplete } from "../../client-autocomplete";
import { ClientWindow } from "../../clients/client-window";
import { Field } from "../../field";
import { TEXT_BUTTON } from "../../styles";
import { clientGap } from "./form-summaries";
import type { InvoiceForm } from "./use-invoice-form";

/** Who the invoice is for, with what is still missing of this client. */
export function ClientSection({ form }: { form: InvoiceForm }) {
  const { values, client, errors } = form;
  const [editing, setEditing] = useState<{ client?: CashflowClient; name?: string } | null>(null);
  const gap = clientGap(client, form.gaps, values.status);
  return (
    <div>
      <Field label={t("Klant")} error={errors.clientId}>
        <ClientAutocomplete
          clients={form.clients}
          selectedClientId={values.clientId}
          onSelectClient={form.chooseClient}
          onCreate={(name) => setEditing({ name })}
        />
      </Field>
      {client && gap && (
        <div className="flex flex-wrap items-center justify-between gap-x-6">
          <p className="text-fin-meta font-medium text-fin-danger">{gap}</p>
          <button type="button" onClick={() => setEditing({ client })} className={cn(TEXT_BUTTON, "-mx-3")}>
            {t("cashflow.completeClient")}
          </button>
        </div>
      )}
      {editing && (
        <ClientWindow
          {...editing}
          onClose={() => setEditing(null)}
          onSaved={(saved) => {
            setEditing(null);
            form.clientSaved(saved);
          }}
        />
      )}
    </div>
  );
}
