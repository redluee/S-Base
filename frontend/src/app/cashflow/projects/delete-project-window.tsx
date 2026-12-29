"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount } from "../cashflow-format";
import { InfoWindow } from "../form-window";
import { GROUP, PRIMARY_BUTTON, ROW, SECONDARY_BUTTON } from "../styles";

const RADIO_FOCUS =
  "has-focus-visible:outline-2 has-focus-visible:outline-solid has-focus-visible:-outline-offset-2 has-focus-visible:outline-fin-accent";

/** Asks what should happen to the invoices of a project before the project goes. */
export function DeleteProjectWindow({ project, onClose, onDelete }: {
  project: CashflowProject;
  onClose: () => void;
  onDelete: (withInvoices: boolean) => Promise<void>;
}) {
  const [withInvoices, setWithInvoices] = useState(false);
  const [busy, setBusy] = useState(false);
  const invoices = formatCount("cashflow.invoiceCount", project.invoiceCount);

  async function submit() {
    setBusy(true);
    await onDelete(withInvoices);
    setBusy(false);
  }

  return (
    <InfoWindow
      title={t("cashflow.deleteTitle", { name: project.name })}
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" onClick={onClose} className={SECONDARY_BUTTON}>
            {t("Annuleren")}
          </Button>
          <Button
            onClick={() => void submit()}
            disabled={busy}
            className={cn(PRIMARY_BUTTON, "bg-fin-danger text-fin-danger-ink hover:bg-fin-danger/90")}
          >
            {t(withInvoices ? "cashflow.deleteProjectAndInvoices" : "cashflow.deleteProject")}
          </Button>
        </>
      }
    >
      <fieldset>
        <legend className="pb-3 text-sm text-fin-subtle">{t("cashflow.projectHasInvoices", { invoices })}</legend>
        <div className={GROUP}>
          {[false, true].map((choice) => (
            <label key={String(choice)} className={cn(ROW, "items-start gap-3 text-sm", RADIO_FOCUS)}>
              <input
                type="radio"
                name="project-invoices"
                checked={withInvoices === choice}
                onChange={() => setWithInvoices(choice)}
                className="mt-0.5 size-4 shrink-0 cursor-pointer accent-fin-fg outline-none"
              />
              <span>
                <span className="block font-semibold text-fin-fg">{t(choice ? "cashflow.deleteInvoicesToo" : "cashflow.keepInvoices")}</span>
                <span className="block text-fin-muted">
                  {choice ? t("cashflow.deleteInvoicesTooText") : t("cashflow.keepInvoicesText", { client: project.clientName })}
                </span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
    </InfoWindow>
  );
}
