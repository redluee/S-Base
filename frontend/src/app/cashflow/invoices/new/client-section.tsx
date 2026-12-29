"use client";

import { t } from "@/lib/lang";
import type { CashflowClient, CashflowProject, CashflowTradeName } from "@/lib/api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ChevronDown, ChevronUp, UserPlus } from "lucide-react";
import { ClientAutocomplete } from "@/app/cashflow/client-autocomplete";
import type { Dispatch, SetStateAction } from "react";
import { Field } from "@/app/cashflow/field";

export function ClientSection({
  clientId,
  clients,
  creatingClient,
  fieldErrors,
  filteredProjects,
  handleCreateClient,
  handleProjectChange,
  handleSelectClient,
  invoiceName,
  newClientAddress,
  newClientEmail,
  newClientKvk,
  newClientName,
  newClientRate,
  projectId,
  setInvoiceName,
  setNewClientAddress,
  setNewClientEmail,
  setNewClientKvk,
  setNewClientName,
  setNewClientRate,
  setShowNewClient,
  setTradeNameId,
  showNewClient,
  tradeNameId,
  tradeNames,
}: {
  clientId: number | "";
  clients: CashflowClient[];
  creatingClient: boolean;
  fieldErrors: Record<string, string | undefined>;
  filteredProjects: CashflowProject[];
  handleCreateClient: () => void | Promise<void>;
  handleProjectChange: (val: string) => void;
  handleSelectClient: (selected: CashflowClient | null) => void;
  invoiceName: string;
  newClientAddress: string;
  newClientEmail: string;
  newClientKvk: string;
  newClientName: string;
  newClientRate: string;
  projectId: number | "";
  setInvoiceName: Dispatch<SetStateAction<string>>;
  setNewClientAddress: Dispatch<SetStateAction<string>>;
  setNewClientEmail: Dispatch<SetStateAction<string>>;
  setNewClientKvk: Dispatch<SetStateAction<string>>;
  setNewClientName: Dispatch<SetStateAction<string>>;
  setNewClientRate: Dispatch<SetStateAction<string>>;
  setShowNewClient: Dispatch<SetStateAction<boolean>>;
  setTradeNameId: Dispatch<SetStateAction<number | "">>;
  showNewClient: boolean;
  tradeNameId: number | "";
  tradeNames: CashflowTradeName[];
}) {
  return (
        <div className="space-y-4 p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
          <h2 className="text-sm font-semibold text-zinc-300">{t("Klant")}, {t("Project")} & {t("Handelsnaam")}</h2>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="space-y-1.5">
              <Field label={t("Selecteer klant")} error={fieldErrors.clientId}>
                <ClientAutocomplete
                  clients={clients}
                  selectedClientId={clientId}
                  onSelectClient={handleSelectClient}
                  placeholder={t("Zoek of selecteer klant")}
                />
              </Field>
              <button
                type="button"
                onClick={() => setShowNewClient(!showNewClient)}
                className="flex min-h-11 items-center gap-1 text-xs text-blue-400 hover:text-blue-300 cursor-pointer"
              >
                <UserPlus className="size-3" />
                {t("Nieuwe klant aanmaken")}
                {showNewClient ? <ChevronUp className="size-3" /> : <ChevronDown className="size-3" />}
              </button>
            </div>
            <div className="space-y-1.5">
              <Field label={t("Selecteer project")} optional>
              <select
                value={projectId}
                onChange={e => handleProjectChange(e.target.value)}
                className="w-full text-sm leading-none bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-blue-500"
              >
                <option value="">{t("(Geen project)")}</option>
                {filteredProjects.map(p => (
                  <option key={p.id} value={p.id}>
                    {p.name}{!clientId ? ` (${p.clientName})` : ""}
                  </option>
                ))}
              </select>
              </Field>
              {!projectId && (
                <Input
                  aria-label={t("Factuurnaam / Omschrijving (optioneel)")}
                  placeholder={t("Factuurnaam / Omschrijving (optioneel)")}
                  value={invoiceName}
                  onChange={e => setInvoiceName(e.target.value)}
                  className="bg-zinc-800 border-zinc-700 text-xs mt-1"
                />
              )}
            </div>
            <Field label={t("Handelsnaam")} optional>
              <select
                value={tradeNameId}
                onChange={e => setTradeNameId(e.target.value === "" ? "" : Number(e.target.value))}
                className="w-full text-sm bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-blue-500"
              >
                <option value="">{t("(Geen handelsnaam / Standaard)")}</option>
                {tradeNames.map(tn => (
                  <option key={tn.id} value={tn.id}>
                    {tn.displayName}
                  </option>
                ))}
              </select>
            </Field>
          </div>
  
          {showNewClient && (
            <div className="mt-2 p-4 bg-zinc-800/60 border border-zinc-700 rounded-lg space-y-3">
              <p className="text-xs font-semibold text-zinc-300">{t("Klant aanmaken")}</p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <Input
                  aria-label={t("Klantnaam")}
                  placeholder={t("Klantnaam")}
                  value={newClientName}
                  onChange={e => setNewClientName(e.target.value)}
                  className="bg-zinc-700 border-zinc-600 text-xs"
                />
                <Input
                  aria-label={t("Klantemail")}
                  placeholder={t("Klantemail")}
                  value={newClientEmail}
                  onChange={e => setNewClientEmail(e.target.value)}
                  className="bg-zinc-700 border-zinc-600 text-xs"
                />
                <Input
                  aria-label={t("Klantadres")}
                  placeholder={t("Klantadres")}
                  value={newClientAddress}
                  onChange={e => setNewClientAddress(e.target.value)}
                  className="bg-zinc-700 border-zinc-600 text-xs sm:col-span-2"
                />
                <Input
                  aria-label={t("KVK-nummer (optioneel)")}
                  placeholder={t("KVK-nummer (optioneel)")}
                  value={newClientKvk}
                  onChange={e => setNewClientKvk(e.target.value)}
                  className="bg-zinc-700 border-zinc-600 text-xs"
                />
                <Input
                  type="number"
                  aria-label={t("Tarief (€/uur)")}
                  placeholder={t("Tarief (€/uur)")}
                  value={newClientRate}
                  onChange={e => setNewClientRate(e.target.value)}
                  className="bg-zinc-700 border-zinc-600 text-xs"
                />
                <Button
                  type="button"
                  onClick={handleCreateClient}
                  disabled={creatingClient || !newClientName.trim()}
                  className="bg-blue-600 hover:bg-blue-700 text-white text-xs self-end"
                >
                  {creatingClient ? t("Aanmaken...") : t("Klant aanmaken")}
                </Button>
              </div>
            </div>
          )}
        </div>
  );
}
