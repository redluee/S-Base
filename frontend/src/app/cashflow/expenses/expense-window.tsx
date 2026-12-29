"use client";

import { DEFAULT_EXPENSE_CATEGORY } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useState } from "react";
import { api, type CashflowExpense, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Disclosure } from "../disclosure";
import { AmountInput, Field, SelectInput, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { GROUP } from "../styles";
import { UploadField, type UploadedFile } from "../upload-field";
import { useSaving } from "../use-saving";
import { DEFAULT_CATEGORIES, expenseDay } from "./expense-utils";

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
    date: expense ? expenseDay(expense) : today(),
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
  const ownCategory = values.category === OWN_CATEGORY;
  const wrongDescription = !values.description.trim();
  const wrongAmount = values.amount === "" || values.amount <= 0;
  const wrongCategory = ownCategory && !values.ownCategory.trim();
  const tradeName = tradeNames.find(({ id }) => id === values.tradeNameId);

  function save() {
    setChecked(true);
    if (wrongDescription || values.amount === "" || wrongAmount || !values.date || wrongCategory) return;
    const input = {
      description: values.description.trim(),
      amount: values.amount,
      category: ownCategory ? values.ownCategory.trim() : values.category,
      date: new Date(values.date).getTime(),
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
      <div className="grid grid-cols-2 gap-x-3 gap-y-4">
        <Field
          label={t("Omschrijving")}
          className="col-span-2"
          error={checked && wrongDescription ? t("Omschrijving van de uitgave is verplicht.") : undefined}
        >
          <TextInput
            autoComplete="off"
            placeholder={t("cashflow.expenseExample")}
            value={values.description}
            onChange={(event) => change({ description: event.target.value })}
          />
        </Field>
        <Field
          label={t("cashflow.amount")}
          className="max-[22.4375rem]:col-span-2"
          error={checked && wrongAmount ? t("Bedrag is verplicht en moet groter zijn dan 0.") : undefined}
        >
          <AmountInput value={values.amount} onValue={(amount) => change({ amount })} />
        </Field>
        <Field
          label={t("Datum")}
          className="max-[22.4375rem]:col-span-2"
          hint={values.date > today() ? t("cashflow.dateInFuture") : undefined}
          error={checked && !values.date ? t("cashflow.expenseDateRequired") : undefined}
        >
          <TextInput type="date" value={values.date} onChange={(event) => change({ date: event.target.value })} />
        </Field>
        <Field label={t("Categorie")} className="col-span-2">
          <SelectInput value={values.category} onChange={(event) => change({ category: event.target.value })}>
            {options.map((category) => (
              <option key={category} value={category}>
                {category}
              </option>
            ))}
            <option value={OWN_CATEGORY}>{t("cashflow.ownCategoryOption")}</option>
          </SelectInput>
        </Field>
        {ownCategory && (
          <Field
            label={t("cashflow.ownCategory")}
            className="col-span-2"
            error={checked && wrongCategory ? t("cashflow.ownCategoryRequired") : undefined}
          >
            <TextInput autoFocus value={values.ownCategory} onChange={(event) => change({ ownCategory: event.target.value })} />
          </Field>
        )}
        <div className="col-span-2">
          <UploadField label={t("Bon / Factuur")} kind="receipt" file={receipt} onChange={setReceipt} onBusy={setUploading} />
        </div>
      </div>
      <div className={cn(GROUP, "mt-5")}>
        {tradeNames.length > 0 && (
          <Disclosure label={t("Handelsnaam")} value={tradeName?.displayName ?? t("cashflow.noTradeName")}>
            <Field label={t("Handelsnaam")} hideLabel>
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
        <Disclosure label={t("cashflow.notes")} value={values.notes.trim()}>
          <Field label={t("cashflow.notes")} hideLabel>
            <TextInput
              placeholder={t("cashflow.notesExample")}
              value={values.notes}
              onChange={(event) => change({ notes: event.target.value })}
            />
          </Field>
        </Disclosure>
      </div>
    </FormWindow>
  );
}
