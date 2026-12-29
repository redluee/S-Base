"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { t } from "@/lib/lang";
import { api, apiErrorMessage } from "@/lib/api";
import type { CashflowClient, CashflowProjectDetail, CashflowTradeName } from "@/lib/api";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { UserPlus, ChevronDown, ChevronUp } from "lucide-react";
import { useActionError } from "@/lib/use-action-error";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Field } from "@/app/cashflow/field";

export function NewProjectClient({
  editId,
  initialProject,
  initialClients,
  tradeNames,
}: {
  editId: number | null;
  initialProject: CashflowProjectDetail | null;
  initialClients: CashflowClient[];
  tradeNames: CashflowTradeName[];
}) {
  const { error: actionError, report } = useActionError();
  const router = useRouter();

  const [clients, setClients] = useState<CashflowClient[]>(initialClients);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  const [clientId, setClientId] = useState<number | "">(initialProject?.clientId ?? "");
  const [tradeNameId, setTradeNameId] = useState<number | "">(initialProject?.tradeNameId ?? "");
  const [name, setName] = useState(initialProject?.name ?? "");
  const [description, setDescription] = useState(initialProject?.description ?? "");
  const [location, setLocation] = useState(initialProject?.location ?? "");

  const [showNewClient, setShowNewClient] = useState(false);
  const [newClientName, setNewClientName] = useState("");
  const [newClientEmail, setNewClientEmail] = useState("");
  const [newClientAddress, setNewClientAddress] = useState("");
  const [newClientKvk, setNewClientKvk] = useState("");
  const [newClientRate, setNewClientRate] = useState("");
  const [creatingClient, setCreatingClient] = useState(false);

  async function handleCreateClient() {
    if (!newClientName.trim()) return;
    setCreatingClient(true);
    try {
      const created = await api.cashflow.clients.create({
        name: newClientName.trim(),
        email: newClientEmail.trim() || null,
        address: newClientAddress.trim() || null,
        kvkNumber: newClientKvk.trim() || null,
        standardRate: newClientRate ? Number(newClientRate) : null,
      });
      setClients(prev => [...prev, created]);
      setClientId(created.id);
      setShowNewClient(false);
      setNewClientName(""); setNewClientEmail(""); setNewClientAddress(""); setNewClientKvk(""); setNewClientRate("");
    } catch (err) {
    report(err, "cashflow.actionFailed");
  } finally {
      setCreatingClient(false);
    }
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!name.trim()) { setError(t("Projectnaam is verplicht.")); return; }
    if (!clientId) { setError(t("Selecteer een klant.")); return; }
    setError("");
    setSaving(true);
    try {
      const data = {
        clientId: Number(clientId),
        tradeNameId: tradeNameId ? Number(tradeNameId) : null,
        name: name.trim(),
        description: description.trim() || null,
        location: location.trim() || null,
      };
      if (editId) {
        await api.cashflow.projects.update(editId, data);
      } else {
        await api.cashflow.projects.create(data);
      }
      router.push("/cashflow/projects");
    } catch (e: unknown) {
      setError(apiErrorMessage(e, "Fout bij opslaan."));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="px-4 sm:px-6 py-6 max-w-2xl mx-auto space-y-6">
      <InlineAlert>{actionError}</InlineAlert>
      <h1 className="text-xl font-bold text-white">{editId ? t("Project bewerken") : t("Nieuw project")}</h1>

      <form onSubmit={handleSubmit} className="space-y-5">
        <div className="space-y-4 p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
          <h2 className="text-sm font-semibold text-zinc-300">{t("Klant")}</h2>
          <Field label={t("Selecteer klant")}>
            <select
              value={clientId}
              onChange={e => setClientId(e.target.value === "" ? "" : Number(e.target.value))}
              className="w-full text-sm bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-blue-500"
            >
              <option value="">{t("Selecteer klant")}</option>
              {clients.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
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

          {showNewClient && (
            <div className="p-4 bg-zinc-800/60 border border-zinc-700 rounded-lg space-y-3">
              <p className="text-xs font-semibold text-zinc-300">{t("Klant aanmaken")}</p>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <Input aria-label={t("Klantnaam")} placeholder={t("Klantnaam")} value={newClientName} onChange={e => setNewClientName(e.target.value)} className="bg-zinc-700 border-zinc-600 text-xs" />
                <Input aria-label={t("Klantemail")} placeholder={t("Klantemail")} value={newClientEmail} onChange={e => setNewClientEmail(e.target.value)} className="bg-zinc-700 border-zinc-600 text-xs" />
                <Input aria-label={t("Klantadres")} placeholder={t("Klantadres")} value={newClientAddress} onChange={e => setNewClientAddress(e.target.value)} className="bg-zinc-700 border-zinc-600 text-xs sm:col-span-2" />
                <Input aria-label={t("KVK-nummer (optioneel)")} placeholder={t("KVK-nummer (optioneel)")} value={newClientKvk} onChange={e => setNewClientKvk(e.target.value)} className="bg-zinc-700 border-zinc-600 text-xs" />
                <Input type="number" aria-label={t("Tarief (€/uur)")} placeholder={t("Tarief (€/uur)")} value={newClientRate} onChange={e => setNewClientRate(e.target.value)} className="bg-zinc-700 border-zinc-600 text-xs" />
                <Button type="button" onClick={handleCreateClient} disabled={creatingClient || !newClientName.trim()} className="bg-blue-600 hover:bg-blue-700 text-white text-xs self-end">
                  {creatingClient ? t("Aanmaken...") : t("Klant aanmaken")}
                </Button>
              </div>
            </div>
          )}
        </div>

        <div className="space-y-4 p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
          <h2 className="text-sm font-semibold text-zinc-300">{t("Projectgegevens")}</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field label={t("Projectnaam")} className="sm:col-span-2">
              <Input value={name} onChange={e => setName(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Naam van het project")} />
            </Field>
            <Field label={t("Projectomschrijving")} className="sm:col-span-2">
              <Input value={description} onChange={e => setDescription(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Optionele beschrijving")} />
            </Field>
            <Field label={t("Locatie")} className="sm:col-span-2">
              <Input value={location} onChange={e => setLocation(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Optionele locatie")} />
            </Field>
            <Field label={t("Handelsnaam")} className="sm:col-span-2">
              <select
                value={tradeNameId}
                onChange={e => setTradeNameId(e.target.value === "" ? "" : Number(e.target.value))}
                className="w-full text-sm bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-blue-500"
              >
                <option value="">{t("Selecteer handelsnaam")} (optioneel)</option>
                {tradeNames.map(tn => <option key={tn.id} value={tn.id}>{tn.displayName}</option>)}
              </select>
            </Field>
          </div>
        </div>

        {error && <p className="text-sm text-rose-400 bg-rose-500/10 border border-rose-500/20 rounded-lg px-4 py-2">{error}</p>}

        <div className="flex gap-3 justify-end">
          <Button type="button" onClick={() => router.push("/cashflow/projects")} className="bg-zinc-800 hover:bg-zinc-700 text-zinc-300 text-sm">
            {t("Annuleer")}
          </Button>
          <Button type="submit" disabled={saving} className="bg-blue-600 hover:bg-blue-700 text-white text-sm">
            {saving ? t("Bezig met opslaan...") : editId ? t("Save Changes") : t("Project aanmaken")}
          </Button>
        </div>
      </form>
    </div>
  );
}
