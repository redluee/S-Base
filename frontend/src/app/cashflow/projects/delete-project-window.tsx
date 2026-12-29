"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount } from "../cashflow-format";
import { InfoWindow } from "../form-window";
import { SECONDARY_BUTTON } from "../styles";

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
            className={cn(SECONDARY_BUTTON, "bg-destructive font-semibold text-zinc-950 hover:bg-destructive/90")}
          >
            {t(withInvoices ? "cashflow.deleteProjectAndInvoices" : "cashflow.deleteProject")}
          </Button>
        </>
      }
    >
      <fieldset className="space-y-1">
        <legend className="pb-2 text-sm text-muted-foreground">{t("cashflow.projectHasInvoices", { invoices })}</legend>
        {[false, true].map((choice) => (
          <label
            key={String(choice)}
            className="flex min-h-11 cursor-pointer items-start gap-3 rounded-lg px-2 py-2.5 text-sm hover:bg-secondary/50 has-focus-visible:ring-2 has-focus-visible:ring-brand"
          >
            <input
              type="radio"
              name="project-invoices"
              checked={withInvoices === choice}
              onChange={() => setWithInvoices(choice)}
              className="mt-0.5 size-4 shrink-0 accent-brand outline-none"
            />
            <span>
              <span className="block font-medium text-foreground">
                {t(choice ? "cashflow.deleteInvoicesToo" : "cashflow.keepInvoices")}
              </span>
              <span className="block text-muted-foreground">
                {choice ? t("cashflow.deleteInvoicesTooText") : t("cashflow.keepInvoicesText", { client: project.clientName })}
              </span>
            </span>
          </label>
        ))}
      </fieldset>
    </InfoWindow>
  );
}
