"use client";

import { type KeyboardEvent, useState } from "react";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { api, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";

const EMPTY = { name: "", email: "", address: "", kvkNumber: "", rate: "" };
const FIELDS: { key: keyof typeof EMPTY; label: string; type?: string; wide?: boolean }[] = [
  { key: "name", label: "Klantnaam" },
  { key: "email", label: "Klantemail", type: "email" },
  { key: "address", label: "Klantadres", wide: true },
  { key: "kvkNumber", label: "KVK-nummer (optioneel)" },
  { key: "rate", label: "Tarief (€/uur)", type: "number" },
];

/**
 * Adds a client from inside another form, so it is no form of its own: Enter adds the client and does not submit
 * that form. Render it while it is closed too: it then keeps what was typed.
 */
export function NewClientForm({ open, onCreated }: { open: boolean; onCreated: (client: CashflowClient) => void }) {
  const [values, setValues] = useState(EMPTY);
  const [creating, setCreating] = useState(false);
  const { error, report, clear } = useActionError();

  async function create() {
    if (!values.name.trim() || creating) return;
    clear();
    setCreating(true);
    try {
      const client = await api.cashflow.clients.create({
        name: values.name.trim(),
        email: values.email.trim() || null,
        address: values.address.trim() || null,
        kvkNumber: values.kvkNumber.trim() || null,
        standardRate: values.rate ? Number(values.rate) : null,
      });
      setValues(EMPTY);
      onCreated(client);
    } catch (err) {
      report(err, "cashflow.actionFailed");
    } finally {
      setCreating(false);
    }
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key !== "Enter") return;
    event.preventDefault();
    void create();
  }

  if (!open) return null;
  return (
    <div className="space-y-3 rounded-lg border border-zinc-700 bg-zinc-800/60 p-4">
      <p className="text-xs font-semibold text-zinc-300">{t("Klant aanmaken")}</p>
      <InlineAlert>{error}</InlineAlert>
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        {FIELDS.map(({ key, label, type, wide }) => (
          <Input
            key={key}
            type={type}
            min={type === "number" ? 0 : undefined}
            step={type === "number" ? "0.01" : undefined}
            aria-label={t(label)}
            placeholder={t(label)}
            value={values[key]}
            onChange={(event) => setValues((current) => ({ ...current, [key]: event.target.value }))}
            onKeyDown={onKeyDown}
            className={`border-zinc-600 bg-zinc-700 text-xs ${wide ? "sm:col-span-2" : ""}`}
          />
        ))}
        <Button
          type="button"
          onClick={() => void create()}
          disabled={creating || !values.name.trim()}
          className="self-end bg-blue-600 text-xs text-white hover:bg-blue-700"
        >
          {creating ? t("Aanmaken...") : t("Klant aanmaken")}
        </Button>
      </div>
    </div>
  );
}
