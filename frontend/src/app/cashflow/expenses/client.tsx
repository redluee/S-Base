"use client";

import { today } from "@backend/shared/dates";
import { ActionErrorScope } from "@/components/ui/action-error";
import { api, type CashflowExpense, type CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro, formatMonth } from "../cashflow-format";
import { EmptyState, NoMatch } from "../empty-state";
import { categoryLooks, SECTIONS } from "../hues";
import { RowIcon } from "../icon-tile";
import { ListRow, RowGroup } from "../list-row";
import { AddButton, PageHeader } from "../page-header";
import { cn } from "@/lib/utils";
import { COLUMNS, PAGE, STICKY } from "../styles";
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
  expenseMoment,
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
  const lookOf = categoryLooks(categories);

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
      <PageHeader title={t("Uitgaven")} look={SECTIONS.expenses}>
        <AddButton label={t("Nieuwe uitgave")} onClick={() => records.edit()} />
      </PageHeader>

      {expenses.length === 0 ? (
        <EmptyState {...SECTIONS.expenses} title={t("cashflow.noExpensesTitle")} text={t("cashflow.noExpensesText")} />
      ) : (
        <>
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
          <div className={cn(COLUMNS, "xl:grid-cols-[minmax(0,1fr)_minmax(0,24rem)]")}>
            <aside aria-label={t("cashflow.perCategory")} className={cn(STICKY, "xl:order-last")}>
              <SpentSummary
                label={totalLabel(filters, year)}
                total={totalOf(found)}
                groups={byCategory(inScope)}
                chosen={filters.category}
                onChoose={(category) => set({ category })}
                lookOf={lookOf}
              />
            </aside>
            {found.length === 0 ? (
              <NoMatch
                onlySearched={!filters.year && !filters.category && !filters.tradeNameId && !filters.receipt}
                onClearSearch={() => set({ q: "" })}
                onClear={() => set(EXPENSE_FILTERS)}
              />
            ) : (
              <div className="flex min-w-0 flex-col gap-6">
                {byMonth(found).map((month) => (
                  <RowGroup key={month.key} label={formatMonth(month.key)} total={formatEuro(month.total)}>
                    {month.expenses.map((expense, index) => (
                      <ListRow
                        key={expense.id}
                        lead={<RowIcon {...lookOf(categoryOf(expense))} />}
                        index={index}
                        title={expense.description}
                        meta={expenseLine(expense)}
                        wide={{
                          meta: categoryOf(expense),
                          // The month and its year are above the rows.
                          columns: [{ key: "date", text: formatDate(expenseMoment(expense), "day"), width: "w-16" }],
                        }}
                        value={formatEuro(expense.amount)}
                        onOpen={() => records.open(expense)}
                      />
                    ))}
                  </RowGroup>
                ))}
              </div>
            )}
          </div>
        </>
      )}

      {opened && (
        <ExpenseRecord
          expense={opened}
          look={lookOf(categoryOf(opened))}
          onClose={records.closeOpened}
          onEdit={() => records.edit(opened)}
          onRemove={() => askRemove(opened)}
        />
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
