"use client";

import { DEFAULT_EXPENSE_CATEGORY } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useState } from "react";
import { api, type CashflowExpense, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { AmountInput, Field, SelectInput, TextInput } from "../field";
import { FormWindow, focusFirstInvalid } from "../form-window";
import { UploadField, type UploadedFile } from "../upload-field";
import { useSaving } from "../use-saving";
import { DEFAULT_CATEGORIES } from "./expense-utils";

const OWN_CATEGORY = "__own__";

export function ExpenseWindow({ expense, categories, tradeNames, onClose, onSaved }: {
  expense?: CashflowExpense;
  /** The categories in use, so one that was typed before can be chosen again. */
  categories: string[];
  tradeNames: CashflowTradeName[];
  onClose: () => void;
  onSaved: (expense: CashflowExpense) => void;
}) {
  const [values, setValues] = useState({
    description: expense?.description ?? "",
    amount: expense?.amount ?? ("" as number | ""),
    date: today(expense?.date ? new Date(expense.date) : undefined),
    category: expense?.category || DEFAULT_EXPENSE_CATEGORY,
    ownCategory: "",
    tradeNameId: expense ? (expense.tradeNameId ?? "") : tradeNames.length === 1 ? tradeNames[0].id : ("" as number | ""),
    notes: expense?.notes ?? "",
  });
  const [receipt, setReceipt] = useState<UploadedFile | null>(
    expense?.receiptPdfPath ? { path: expense.receiptPdfPath, name: expense.receiptPdfName || t("Bon.pdf") } : null,
  );
  const [uploading, setUploading] = useState(false);
  const [checked, setChecked] = useState(false);
  const { saving, error, run } = useSaving();
  const change = (part: Partial<typeof values>) => setValues((typed) => ({ ...typed, ...part }));

  const options = [...new Set([...DEFAULT_CATEGORIES, ...categories, ...(expense?.category ? [expense.category] : [])])];
  const wrongDescription = !values.description.trim();
  const wrongAmount = values.amount === "" || values.amount <= 0;

  function save() {
    setChecked(true);
    if (wrongDescription || values.amount === "" || wrongAmount) return focusFirstInvalid();
    const input = {
      description: values.description.trim(),
      amount: values.amount,
      category: (values.category === OWN_CATEGORY ? values.ownCategory.trim() : values.category) || DEFAULT_EXPENSE_CATEGORY,
      date: new Date(values.date || today()).getTime(),
      tradeNameId: values.tradeNameId || null,
      receiptPdfPath: receipt?.path ?? null,
      receiptPdfName: receipt?.name ?? null,
      notes: values.notes.trim() || null,
    };
    void run(async () =>
      onSaved(expense ? await api.cashflow.expenses.update(expense.id, input) : await api.cashflow.expenses.create(input)),
    );
  }

  return (
    <FormWindow
      title={t(expense ? "Uitgave bewerken" : "Nieuwe uitgave")}
      onClose={onClose}
      onSubmit={save}
      submitLabel={t(expense ? "Opslaan" : "cashflow.addExpense")}
      busy={saving}
      submitDisabled={uploading}
      error={error}
    >
      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          label={t("Omschrijving")}
          className="sm:col-span-2"
          error={checked && wrongDescription ? t("Omschrijving van de uitgave is verplicht.") : undefined}
        >
          <TextInput
            autoComplete="off"
            placeholder={t("bijv. Server hosting, Adobe abonnement, Monitor")}
            value={values.description}
            onChange={(event) => change({ description: event.target.value })}
          />
        </Field>
        <Field label={t("cashflow.amount")} error={checked && wrongAmount ? t("Bedrag is verplicht en moet groter zijn dan 0.") : undefined}>
          <AmountInput value={values.amount} onValue={(amount) => change({ amount })} />
        </Field>
        <Field label={t("Datum")}>
          <TextInput type="date" value={values.date} onChange={(event) => change({ date: event.target.value })} />
        </Field>
        <Field label={t("Categorie")} className={values.category === OWN_CATEGORY ? undefined : "sm:col-span-2"}>
          <SelectInput value={values.category} onChange={(event) => change({ category: event.target.value })}>
            {options.map((category) => (
              <option key={category} value={category}>
                {category}
              </option>
            ))}
            <option value={OWN_CATEGORY}>{t("Aangepaste categorie...")}</option>
          </SelectInput>
        </Field>
        {values.category === OWN_CATEGORY && (
          <Field label={t("cashflow.ownCategory")}>
            <TextInput autoFocus value={values.ownCategory} onChange={(event) => change({ ownCategory: event.target.value })} />
          </Field>
        )}
        {tradeNames.length > 0 && (
          <Field label={t("Handelsnaam")} optional className="sm:col-span-2">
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
        <Field label={t("cashflow.notes")} optional className="sm:col-span-2">
          <TextInput
            placeholder={t("cashflow.notesExample")}
            value={values.notes}
            onChange={(event) => change({ notes: event.target.value })}
          />
        </Field>
        <div className="sm:col-span-2">
          <UploadField label={t("Bon / Factuur")} kind="receipt" file={receipt} onChange={setReceipt} onBusy={setUploading} />
        </div>
      </div>
    </FormWindow>
  );
}
