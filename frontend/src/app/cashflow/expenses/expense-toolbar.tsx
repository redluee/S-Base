"use client";

import { Building2, Calendar, ReceiptText, Tag } from "lucide-react";
import type { CashflowExpense, CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { ListToolbar } from "../list-toolbar";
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
  { value: "", label: "cashflow.allReceipts" },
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
      choices={[
        {
          icon: Calendar,
          label: t("Jaar"),
          value: year,
          options: [{ value: ALL_YEARS, label: t("Alle jaren") }, ...years.map((value) => ({ value, label: value }))],
          onChange: (value) => onChange({ year: value === usualYear ? "" : value }),
          chip: year === usualYear ? undefined : year === ALL_YEARS ? t("Alle jaren") : year,
          onClear: () => onChange({ year: "" }),
        },
        {
          icon: Tag,
          label: t("Categorie"),
          value: category,
          options: [{ value: "", label: t("Alle categorieën") }, ...categories.map((value) => ({ value, label: value }))],
          onChange: (value) => onChange({ category: value }),
          chip: category || undefined,
          onClear: () => onChange({ category: "" }),
        },
        (tradeNames.length > 1 || tradeNameId !== "") && {
          icon: Building2,
          label: t("Handelsnaam"),
          value: tradeNameId,
          options: [
            { value: "", label: t("Alle handelsnamen") },
            { value: NO_TRADE_NAME, label: t("cashflow.noTradeName") },
            ...tradeNames.map(({ id, displayName }) => ({ value: String(id), label: displayName })),
          ],
          onChange: (value) => onChange({ tradeNameId: value }),
          chip: tradeNameId === "" ? undefined : (tradeName ?? t(tradeNameId === NO_TRADE_NAME ? "cashflow.noTradeName" : "Handelsnaam")),
          onClear: () => onChange({ tradeNameId: "" }),
        },
        {
          icon: ReceiptText,
          label: t("cashflow.receipt"),
          value: receipt,
          options: RECEIPT_CHOICES.map(({ value, label }) => ({ value, label: value ? `${t(label)} (${countOf(value)})` : t(label) })),
          onChange: (value) => onChange({ receipt: value }),
          chip: receipt === "" ? undefined : t(receiptLabel || "cashflow.receipt"),
          onClear: () => onChange({ receipt: "" }),
        },
      ]}
    />
  );
}
