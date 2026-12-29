"use client";

import { today } from "@backend/shared/dates";
import { ReceiptEuro, SearchX } from "lucide-react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { api, type CashflowExpense, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatEuro, formatMonth } from "../cashflow-format";
import { EmptyState } from "../empty-state";
import { ListRow, RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { PAGE, SECONDARY_BUTTON } from "../styles";
import { useRecords } from "../use-records";
import { useUrlFilters } from "../use-url-filters";
import { ExpenseRecord } from "./expense-record";
import { ExpenseToolbar } from "./expense-toolbar";
import {
  ALL_YEARS,
  byCategory,
  byMonth,
  categoryOf,
  defaultYear,
  EXPENSE_FILTERS,
  expenseLine,
  expenseMonth,
  filterExpenses,
  totalLabel,
  totalOf,
} from "./expense-utils";
import { ExpenseWindow } from "./expense-window";
import { SpentSummary } from "./spent-summary";

export function ExpensesClient({ initialExpenses, tradeNames }: {
  initialExpenses: CashflowExpense[];
  tradeNames: CashflowTradeName[];
}) {
  const records = useRecords(initialExpenses, (expense) => expense.description);
  const { items: expenses, form, opened } = records;
  const { filters, set } = useUrlFilters(EXPENSE_FILTERS);

  const usualYear = defaultYear(expenses, today().slice(0, 4));
  const year = filters.year || usualYear;
  const inScope = filterExpenses(expenses, filters, year);
  const found = filters.category ? inScope.filter((expense) => categoryOf(expense) === filters.category) : inScope;
  const categories = [...new Set(expenses.map(categoryOf))].sort((a, b) => a.localeCompare(b, "nl"));

  function saved(expense: CashflowExpense) {
    records.saved(expense);
    // Otherwise an expense of another year is saved out of sight.
    const itsYear = expenseMonth(expense).slice(0, 4);
    if (year !== ALL_YEARS && itsYear !== year) set({ year: itsYear });
  }

  const askRemove = (expense: CashflowExpense) =>
    void records.askRemove(
      expense,
      { title: t("Deze uitgave verwijderen?"), description: `${expense.description} · ${formatEuro(expense.amount)}` },
      () => api.cashflow.expenses.delete(expense.id),
    );

  return (
    <ActionErrorScope state={records.actionError} className={PAGE}>
      {records.dialog}
      <PageHeader title={t("Uitgaven")}>
        <AddButton label={t("Nieuwe uitgave")} onClick={() => records.edit()} />
      </PageHeader>

      {expenses.length === 0 ? (
        <EmptyState icon={ReceiptEuro} title={t("cashflow.noExpensesTitle")} text={t("cashflow.noExpensesText")} />
      ) : (
        <>
          <div className="-mt-2 flex flex-col gap-2.5">
            <SpentSummary
              label={totalLabel(filters, year)}
              total={totalOf(found)}
              groups={byCategory(inScope)}
              chosen={filters.category}
              onChoose={(category) => set({ category })}
            />
            <ExpenseToolbar
              filters={filters}
              year={year}
              usualYear={usualYear}
              onChange={set}
              expenses={expenses}
              categories={categories}
              tradeNames={tradeNames}
              count={found.length}
            />
          </div>
          {found.length === 0 ? (
            <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t("cashflow.noMatchText")}>
              <Button variant="outline" onClick={() => set(EXPENSE_FILTERS)} className={SECONDARY_BUTTON}>
                {t("Wis filters")}
              </Button>
            </EmptyState>
          ) : (
            <div className="flex flex-col gap-6">
              {byMonth(found).map((month) => (
                <RowGroup key={month.key} label={formatMonth(month.key)} total={formatEuro(month.total)}>
                  {month.expenses.map((expense) => (
                    <ListRow
                      key={expense.id}
                      title={expense.description}
                      meta={expenseLine(expense)}
                      value={formatEuro(expense.amount)}
                      onOpen={() => records.open(expense)}
                    />
                  ))}
                </RowGroup>
              ))}
            </div>
          )}
        </>
      )}

      {opened && (
        <ExpenseRecord expense={opened} onClose={records.closeOpened} onEdit={() => records.edit(opened)} onRemove={() => askRemove(opened)} />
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
    </ActionErrorScope>
  );
}
