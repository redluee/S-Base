"use client";

import type { CashflowExpense, CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { Field, SelectInput } from "../field";
import { ChoiceChips, ListToolbar } from "../list-toolbar";
import {
  ALL_YEARS,
  categoryOf,
  EXPENSE_FILTERS,
  type ExpenseFilters,
  filterExpenses,
  NO_TRADE_NAME,
  WITH_RECEIPT,
  WITHOUT_RECEIPT,
  yearsOf,
} from "./expense-utils";

const RECEIPT_CHOICES = [
  { value: "", label: "Alle" },
  { value: WITH_RECEIPT, label: "cashflow.withReceipt" },
  { value: WITHOUT_RECEIPT, label: "cashflow.withoutReceipt" },
];

/** Search and the filters of the list with expenses. */
export function ExpenseToolbar({ filters, year, usualYear, onChange, expenses, categories, tradeNames, count }: {
  filters: ExpenseFilters;
  /** The year that is shown. */
  year: string;
  /** The year that is shown when none is chosen. */
  usualYear: string;
  onChange: (change: Partial<ExpenseFilters>, options?: { typing: boolean }) => void;
  expenses: CashflowExpense[];
  categories: string[];
  tradeNames: CashflowTradeName[];
  /** How many expenses the filters leave over. */
  count: number;
}) {
  const { category, tradeNameId, receipt } = filters;
  const years = [...new Set([...yearsOf(expenses), ...(year === ALL_YEARS ? [] : [year])])].sort().reverse();
  const tradeName = tradeNames.find((item) => item.id === Number(tradeNameId))?.displayName;
  const receiptLabel = receipt && RECEIPT_CHOICES.find(({ value }) => value === receipt)?.label;
  const countOf = (value: string) =>
    filterExpenses(expenses, { ...filters, receipt: value }, year).filter((expense) => !category || categoryOf(expense) === category).length;

  return (
    <ListToolbar
      query={filters.q}
      onQuery={(q) => onChange({ q }, { typing: true })}
      searchLabel={t("cashflow.searchExpenses")}
      count={expenses.length}
      onClear={() => onChange(EXPENSE_FILTERS)}
      result={formatCount("cashflow.expenseCount", count)}
      chips={[
        year !== usualYear && { label: year === ALL_YEARS ? t("Alle jaren") : year, onRemove: () => onChange({ year: "" }) },
        category !== "" && { label: category, onRemove: () => onChange({ category: "" }) },
        tradeNameId !== "" && {
          label: tradeName ?? t(tradeNameId === NO_TRADE_NAME ? "cashflow.noTradeName" : "Handelsnaam"),
          onRemove: () => onChange({ tradeNameId: "" }),
        },
        receipt !== "" && { label: t(receiptLabel || "cashflow.receipt"), onRemove: () => onChange({ receipt: "" }) },
      ]}
    >
      <Field label={t("Jaar")}>
        <SelectInput value={year} onChange={(event) => onChange({ year: event.target.value === usualYear ? "" : event.target.value })}>
          <option value={ALL_YEARS}>{t("Alle jaren")}</option>
          {years.map((value) => (
            <option key={value} value={value}>
              {value}
            </option>
          ))}
        </SelectInput>
      </Field>
      <Field label={t("Categorie")}>
        <SelectInput value={category} onChange={(event) => onChange({ category: event.target.value })}>
          <option value="">{t("Alle categorieën")}</option>
          {categories.map((value) => (
            <option key={value} value={value}>
              {value}
            </option>
          ))}
        </SelectInput>
      </Field>
      {(tradeNames.length > 1 || tradeNameId !== "") && (
        <Field label={t("Handelsnaam")}>
          <SelectInput value={tradeNameId} onChange={(event) => onChange({ tradeNameId: event.target.value })}>
            <option value="">{t("Alle handelsnamen")}</option>
            <option value={NO_TRADE_NAME}>{t("cashflow.noTradeName")}</option>
            {tradeNames.map((item) => (
              <option key={item.id} value={item.id}>
                {item.displayName}
              </option>
            ))}
          </SelectInput>
        </Field>
      )}
      <ChoiceChips
        label={t("cashflow.receipt")}
        value={receipt}
        options={RECEIPT_CHOICES.map(({ value, label }) => ({ value, label: t(label), count: countOf(value) }))}
        onChange={(value) => onChange({ receipt: value })}
      />
    </ListToolbar>
  );
}
