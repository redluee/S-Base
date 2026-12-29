"use client";

import { useState } from "react";
import { api, type CashflowClient, type CashflowProject, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ClientAutocomplete } from "../client-autocomplete";
import { ClientWindow } from "../clients/client-window";
import { Disclosure } from "../disclosure";
import { Field, SelectInput, TextArea, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { GROUP } from "../styles";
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
  const clientIsFixed = project !== undefined && project.invoiceCount > 0;
  const tradeName = tradeNames.find(({ id }) => id === values.tradeNameId);

  function save() {
    setChecked(true);
    if (wrongName || !values.clientId) return;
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
      submitLabel={t(project ? "Opslaan" : "Project toevoegen")}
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
        {clientIsFixed ? (
          <Field label={t("Klant")} hint={t("cashflow.projectClientFixed")}>
            <TextInput readOnly value={project.clientName} className="cursor-default bg-fin-inset text-fin-subtle dark:bg-fin-inset" />
          </Field>
        ) : (
          <Field label={t("Klant")} error={checked && !values.clientId ? t("Selecteer een klant.") : undefined}>
            <ClientAutocomplete
              clients={clients}
              selectedClientId={values.clientId}
              onSelectClient={(client) => change({ clientId: client?.id ?? "" })}
              onCreate={setNewClient}
            />
          </Field>
        )}
      </div>
      <div className={cn(GROUP, "mt-5")}>
        {(tradeNames.length > 0 || values.tradeNameId) && (
          <Disclosure label={t("Handelsnaam")} value={tradeName?.displayName ?? t("cashflow.noTradeName")}>
            <Field label={t("Handelsnaam")} hideLabel hint={t("cashflow.projectTradeNameHint")}>
              <SelectInput value={values.tradeNameId} onChange={(event) => change({ tradeNameId: Number(event.target.value) || "" })}>
                <option value="">{t("cashflow.noTradeName")}</option>
                {tradeNames.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.displayName}
                  </option>
                ))}
              </SelectInput>
            </Field>
          </Disclosure>
        )}
        <Disclosure label={t("Locatie")} value={values.location.trim()}>
          <Field label={t("Locatie")} hideLabel>
            <TextInput value={values.location} onChange={(event) => change({ location: event.target.value })} />
          </Field>
        </Disclosure>
        <Disclosure label={t("Omschrijving")} value={values.description.trim()}>
          <Field label={t("Omschrijving")} hideLabel>
            <TextArea rows={3} value={values.description} onChange={(event) => change({ description: event.target.value })} />
          </Field>
        </Disclosure>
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
