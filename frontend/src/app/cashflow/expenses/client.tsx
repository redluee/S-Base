"use client";

import { today } from "@backend/shared/dates";
import { FileText, Paperclip, Pencil, Plus, Receipt, SearchX, Trash2 } from "lucide-react";
import { useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowExpense, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount, formatDate, formatEuro, formatMonth } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import { EmptyState } from "../empty-state";
import { SelectInput } from "../field";
import { FilterBar } from "../filter-bar";
import { PageHeader } from "../page-header";
import { RecordList, RecordRow } from "../record-row";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { CategoryBreakdown } from "./category-breakdown";
import {
  ALL_YEARS,
  byCategory,
  byMonth,
  categoryOf,
  defaultYear,
  EXPENSE_FILTERS,
  expenseMoment,
  expenseMonth,
  filterExpenses,
  NO_TRADE_NAME,
  totalOf,
  yearsOf,
} from "./expense-utils";
import { ExpenseWindow } from "./expense-window";

export function ExpensesClient({ initialExpenses, tradeNames }: {
  initialExpenses: CashflowExpense[];
  tradeNames: CashflowTradeName[];
}) {
  const records = useRecords(initialExpenses, (expense) => expense.description);
  const { items: expenses, form } = records;
  const { filters, set } = useUrlFilters(EXPENSE_FILTERS);
  const [receipt, setReceipt] = useState<CashflowExpense | null>(null);

  const year = filters.year || defaultYear(expenses, today().slice(0, 4));
  const inScope = filterExpenses(expenses, filters, year);
  const found = filters.category ? inScope.filter((expense) => categoryOf(expense) === filters.category) : inScope;
  const categories = [...new Set(expenses.map(categoryOf))].sort((a, b) => a.localeCompare(b, "nl"));
  const years = [...new Set([...yearsOf(expenses), ...(year === ALL_YEARS ? [] : [year])])].sort().reverse();
  const active = [filters.category, filters.tradeNameId, filters.year].filter(Boolean).length;
  const clear = () => set(EXPENSE_FILTERS);

  function saved(expense: CashflowExpense) {
    records.saved(expense);
    // Otherwise an expense of another year is saved out of sight.
    const itsYear = expenseMonth(expense).slice(0, 4);
    if (year !== ALL_YEARS && itsYear !== year) set({ year: itsYear });
  }

  const remove = (expense: CashflowExpense) =>
    records.askRemove(
      expense,
      { title: t("Deze uitgave verwijderen?"), description: `${expense.description} · ${formatEuro(expense.amount)}` },
      () => api.cashflow.expenses.delete(expense.id),
    );

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Uitgaven")}>
        <Button onClick={() => records.edit()} className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuwe uitgave")}
        </Button>
      </PageHeader>

      {expenses.length === 0 ? (
        <EmptyState icon={Receipt} title={t("cashflow.noExpensesTitle")} text={t("cashflow.noExpensesText")} />
      ) : (
        <>
          <FilterBar
            query={filters.q}
            onQuery={(q) => set({ q }, { typing: true })}
            searchLabel={t("cashflow.searchExpenses")}
            active={active}
            onClear={clear}
          >
            <SelectInput aria-label={t("Jaar")} value={year} onChange={(event) => set({ year: event.target.value })} className="sm:w-32">
              <option value={ALL_YEARS}>{t("Alle jaren")}</option>
              {years.map((value) => (
                <option key={value} value={value}>
                  {value}
                </option>
              ))}
            </SelectInput>
            <SelectInput
              aria-label={t("Categorie")}
              value={filters.category}
              onChange={(event) => set({ category: event.target.value })}
              className="sm:w-56"
            >
              <option value="">{t("Alle categorieën")}</option>
              {categories.map((category) => (
                <option key={category} value={category}>
                  {category}
                </option>
              ))}
            </SelectInput>
            {tradeNames.length > 1 && (
              <SelectInput
                aria-label={t("Handelsnaam")}
                value={filters.tradeNameId}
                onChange={(event) => set({ tradeNameId: event.target.value })}
                className="sm:w-52"
              >
                <option value="">{t("Alle handelsnamen")}</option>
                <option value={NO_TRADE_NAME}>{t("cashflow.noTradeName")}</option>
                {tradeNames.map((tradeName) => (
                  <option key={tradeName.id} value={tradeName.id}>
                    {tradeName.displayName}
                  </option>
                ))}
              </SelectInput>
            )}
          </FilterBar>

          <div>
            <p className="text-sm text-muted-foreground">
              {t(year === ALL_YEARS ? "cashflow.spentInAll" : "cashflow.spentIn", { year })}
            </p>
            <p role="status" className="flex flex-wrap items-baseline gap-x-3">
              <span className="text-3xl font-semibold text-foreground">{formatEuro(totalOf(found))}</span>
              <span className="text-sm text-muted-foreground">{formatCount("cashflow.expenseCount", found.length)}</span>
            </p>
          </div>

          <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_18rem]">
            {inScope.length > 0 && (
              <div className="min-w-0 lg:order-last">
                <CategoryBreakdown groups={byCategory(inScope)} chosen={filters.category} onChoose={(category) => set({ category })} />
              </div>
            )}
            {found.length === 0 ? (
              <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
                <Button variant="outline" onClick={clear} className={SECONDARY_BUTTON}>
                  {t("Wis filters")}
                </Button>
              </EmptyState>
            ) : (
              <div className="min-w-0 space-y-6">
                {byMonth(found).map((month) => (
                  <section key={month.key} aria-labelledby={`month-${month.key}`}>
                    <div className="flex items-baseline justify-between gap-4 px-4 pb-2 text-sm">
                      <h2 id={`month-${month.key}`} className="font-medium text-foreground first-letter:uppercase">
                        {formatMonth(month.key)}
                      </h2>
                      <p className="text-muted-foreground tabular-nums">{formatEuro(month.total)}</p>
                    </div>
                    <RecordList label={formatMonth(month.key)}>
                      {month.expenses.map((expense) => (
                        <RecordRow
                          key={expense.id}
                          title={expense.description}
                          details={[
                            [formatDate(expenseMoment(expense)), categoryOf(expense), expense.tradeNameDisplay],
                            [expense.notes],
                          ]}
                          value={formatEuro(expense.amount)}
                          attachment={
                            expense.receiptPdfPath
                              ? {
                                  icon: Paperclip,
                                  label: t("cashflow.receiptOf", { name: expense.description }),
                                  onOpen: () => setReceipt(expense),
                                }
                              : null
                          }
                          onOpen={() => records.edit(expense)}
                          menu={[
                            { icon: Pencil, label: t("Bewerken"), onSelect: () => records.edit(expense) },
                            expense.receiptPdfPath && { icon: FileText, label: t("Bon bekijken"), onSelect: () => setReceipt(expense) },
                            { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => void remove(expense) },
                          ]}
                        />
                      ))}
                    </RecordList>
                  </section>
                ))}
              </div>
            )}
          </div>
        </>
      )}

      {form && (
        <ExpenseWindow
          expense={form.item}
          categories={categories}
          tradeNames={tradeNames}
          onClose={records.close}
          onSaved={saved}
        />
      )}
      {receipt?.receiptPdfPath && (
        <DocumentWindow
          title={receipt.description}
          path={receipt.receiptPdfPath}
          fileName={receipt.receiptPdfName || t("Bon.pdf")}
          onClose={() => setReceipt(null)}
        />
      )}
    </ActionErrorScope>
  );
}
