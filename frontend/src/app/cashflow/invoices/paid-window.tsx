"use client";

import { today } from "@backend/shared/dates";
import { useState } from "react";
import { api, type CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatEuro } from "../cashflow-format";
import { Field, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { useSaving } from "../use-saving";

/** Asks when an invoice was paid; that date decides in which year the income counts. */
export function PaidWindow({ invoice, onClose, onSaved }: {
  invoice: { id: number; invoiceNumber: string; clientName: string; total: number; datePaid: number | null };
  onClose: () => void;
  onSaved: (invoice: CashflowInvoiceFull) => void;
}) {
  const [date, setDate] = useState(() => today(invoice.datePaid ? new Date(invoice.datePaid) : undefined));
  const { saving, error, run } = useSaving();
  return (
    <FormWindow
      title={t("cashflow.paidTitle", { number: invoice.invoiceNumber })}
      subtitle={`${invoice.clientName} · ${formatEuro(invoice.total)}`}
      onClose={onClose}
      onSubmit={() =>
        void run(async () => onSaved(await api.cashflow.invoices.markAsPaid(invoice.id, new Date(date).getTime())))
      }
      submitLabel={t(invoice.datePaid ? "Opslaan" : "Markeer als betaald")}
      busy={saving}
      submitDisabled={!date}
      error={error}
    >
      <Field label={t("Datum van betaling")} hint={t("cashflow.paidHint")}>
        <TextInput type="date" required value={date} onChange={(event) => setDate(event.target.value)} />
      </Field>
    </FormWindow>
  );
}
