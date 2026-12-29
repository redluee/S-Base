"use client";

import { useState } from "react";
import { api, type CashflowClient, type CashflowProject, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { ClientAutocomplete } from "../client-autocomplete";
import { ClientWindow } from "../clients/client-window";
import { Field, SelectInput, TextArea, TextInput } from "../field";
import { FormWindow, focusFirstInvalid } from "../form-window";
import { useSaving } from "../use-saving";

export function ProjectWindow({ project, clientId, clients, tradeNames, onClose, onSaved, onClientCreated }: {
  project?: CashflowProject;
  /** The client a new project starts with. */
  clientId?: number;
  clients: CashflowClient[];
  tradeNames: CashflowTradeName[];
  onClose: () => void;
  onSaved: (project: CashflowProject) => void;
  onClientCreated: (client: CashflowClient) => void;
}) {
  const [values, setValues] = useState({
    name: project?.name ?? "",
    clientId: (project?.clientId ?? clientId ?? "") as number | "",
    description: project?.description ?? "",
    location: project?.location ?? "",
    tradeNameId: (project ? (project.tradeNameId ?? "") : tradeNames.length === 1 ? tradeNames[0].id : "") as number | "",
  });
  const [newClient, setNewClient] = useState<string | null>(null);
  const [checked, setChecked] = useState(false);
  const { saving, error, run } = useSaving();
  const change = (part: Partial<typeof values>) => setValues((typed) => ({ ...typed, ...part }));
  const wrongName = !values.name.trim();

  function save() {
    setChecked(true);
    if (wrongName || !values.clientId) return focusFirstInvalid();
    const input = {
      name: values.name.trim(),
      clientId: values.clientId,
      tradeNameId: values.tradeNameId || null,
      description: values.description.trim() || null,
      location: values.location.trim() || null,
    };
    void run(async () =>
      onSaved(project ? await api.cashflow.projects.update(project.id, input) : await api.cashflow.projects.create(input)),
    );
  }

  return (
    <FormWindow
      title={t(project ? "Project bewerken" : "Nieuw project")}
      onClose={onClose}
      onSubmit={save}
      submitLabel={t(project ? "Opslaan" : "Project aanmaken")}
      busy={saving}
      error={error}
    >
      <div className="grid gap-4">
        <Field label={t("cashflow.name")} error={checked && wrongName ? t("Projectnaam is verplicht.") : undefined}>
          <TextInput
            autoComplete="off"
            placeholder={t("cashflow.projectExample")}
            value={values.name}
            onChange={(event) => change({ name: event.target.value })}
          />
        </Field>
        <Field label={t("Klant")} error={checked && !values.clientId ? t("Selecteer een klant.") : undefined}>
          <ClientAutocomplete
            clients={clients}
            selectedClientId={values.clientId}
            onSelectClient={(client) => change({ clientId: client?.id ?? "" })}
            onCreate={setNewClient}
          />
        </Field>
        <Field label={t("Locatie")} optional>
          <TextInput value={values.location} onChange={(event) => change({ location: event.target.value })} />
        </Field>
        <Field label={t("Omschrijving")} optional>
          <TextArea rows={3} value={values.description} onChange={(event) => change({ description: event.target.value })} />
        </Field>
        {(tradeNames.length > 0 || values.tradeNameId) && (
          <Field label={t("Handelsnaam")} optional hint={t("cashflow.projectTradeNameHint")}>
            <SelectInput value={values.tradeNameId} onChange={(event) => change({ tradeNameId: Number(event.target.value) || "" })}>
              <option value="">{t("cashflow.noTradeName")}</option>
              {tradeNames.map((tradeName) => (
                <option key={tradeName.id} value={tradeName.id}>
                  {tradeName.displayName}
                </option>
              ))}
            </SelectInput>
          </Field>
        )}
      </div>
      {newClient !== null && (
        <ClientWindow
          name={newClient}
          onClose={() => setNewClient(null)}
          onSaved={(client) => {
            setNewClient(null);
            onClientCreated(client);
            change({ clientId: client.id });
          }}
        />
      )}
    </FormWindow>
  );
}
