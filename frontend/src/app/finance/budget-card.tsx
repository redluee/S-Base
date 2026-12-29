"use client";

import { useEffect, useState } from "react";
import type { FinanceDashboard, FinanceTransaction } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { formatAbsMoney, formatDayMonthYear, formatMonthLabel, formatOutgoingMoney } from "./lib/finance-format";
import { budgetDaysLeft, easeBack, easeCubic, spentPercent } from "./lib/finance-overview";
import { ShapeIcon } from "./shapes";
import { Sheet } from "./sheet";
import { Action, EmptyNote, Notice, errorText } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";
import { mixNumber, useTween } from "./use-tween";

type Budget = NonNullable<FinanceDashboard["budget"]>;

/** Budget card from the design; tapping it lists the expenses that count against the budget. */
export function BudgetCard({ budget, date, today }: { budget: Budget; date: string; today: string }) {
  const [open, setOpen] = useState(false);
  const press = usePress();
  const remaining = useTween(budget.remainingCents, 0, mixNumber, easeCubic);
  const spent = useTween(spentPercent(budget.spendingCents, budget.limitCents), 0, mixNumber, easeBack);
  const over = budget.remainingCents < 0;
  const daysLeft = budgetDaysLeft(budget.month, today);
  const days =
    daysLeft === null
      ? t("finance.overview.monthClosed")
      : daysLeft === 0
        ? t("finance.overview.lastDay")
        : daysLeft === 1
          ? t("finance.overview.dayLeft")
          : t("finance.overview.daysLeft", { count: String(daysLeft) });
  const title = t("finance.budget.transactions", { month: formatMonthLabel(budget.month) });

  return (
    <>
      <button
        type="button"
        aria-haspopup="dialog"
        onClick={() => setOpen(true)}
        {...mergePress(press, {})}
        className="fin-press fin-focus relative flex w-full cursor-pointer flex-col gap-3.5 overflow-hidden rounded-fin-card bg-fin-budget px-5 pt-5 pb-[22px] text-left text-fin-fg"
      >
        <svg aria-hidden="true" width="190" height="170" viewBox="0 0 190 170" className="absolute -right-9 -bottom-10">
          <polygon points="95,0 190,170 0,170" className="fill-fin-accent" fillOpacity="0.14" />
        </svg>
        <span className="relative flex flex-col gap-0.5">
          <span className="fin-eyebrow text-fin-budget-label">
            {t(over ? "finance.overview.budgetOverBy" : "finance.overview.budgetRemaining")}
          </span>
          <span className="fin-num text-fin-figure whitespace-nowrap text-fin-strong">{formatAbsMoney(remaining)}</span>
        </span>
        <span aria-hidden="true" className="relative block h-3 overflow-hidden rounded-full bg-fin-budget-track">
          <span className="block h-full rounded-full bg-fin-accent" style={{ width: `${Math.max(0, spent).toFixed(2)}%` }} />
        </span>
        <span className="relative flex flex-wrap justify-between gap-x-3 gap-y-1 text-fin-meta font-medium text-fin-budget-note">
          <span>
            {t("finance.budget.summary", { spent: formatAbsMoney(budget.spendingCents), limit: formatAbsMoney(budget.limitCents) })}
          </span>
          <span className="text-right">{days}</span>
        </span>
      </button>
      <Sheet
        open={open}
        onClose={() => setOpen(false)}
        title={title}
        caption={t("finance.overview.budgetCaption")}
        icon={<ShapeIcon shape="triangle" className="text-fin-accent" />}
      >
        <BudgetTransactions key={date} date={date} />
      </Sheet>
    </>
  );
}

interface Page {
  entries: FinanceTransaction[];
  total: number;
  page: number;
}

function BudgetTransactions({ date }: { date: string }) {
  const [state, setState] = useState<Page | null>(null);
  const [error, setError] = useState("");
  const [request, setRequest] = useState({ page: 1, attempt: 0 });
  const current = state;

  useEffect(() => {
    let active = true;
    financeApi
      .budgetTransactions(date, request.page)
      .then((result) => {
        if (!active) return;
        setError("");
        setState((previous) => ({
          entries: request.page > 1 && previous ? [...previous.entries, ...result.entries] : result.entries,
          total: result.total,
          page: request.page,
        }));
      })
      .catch((reason) => {
        if (active) setError(errorText(reason));
      });
    return () => {
      active = false;
    };
  }, [date, request]);

  if (error)
    return (
      <div className="flex flex-col items-start gap-3">
        <Notice error>{error}</Notice>
        <Action variant="outline" size="sm" onClick={() => setRequest((value) => ({ ...value, attempt: value.attempt + 1 }))}>
          {t("finance.retry")}
        </Action>
      </div>
    );
  if (!current)
    return (
      <div aria-busy="true" className="flex flex-col gap-0.5 overflow-hidden rounded-fin-group">
        {Array.from({ length: 4 }, (_, index) => (
          <span key={index} className="h-[60px] animate-pulse bg-fin-surface" />
        ))}
      </div>
    );
  if (current.entries.length === 0) return <EmptyNote>{t("finance.overview.budgetEmpty")}</EmptyNote>;
  const loadingMore = request.page > current.page;
  return (
    <div className="flex flex-col gap-3">
      <ul className="m-0 flex list-none flex-col gap-0.5 overflow-hidden rounded-fin-group p-0">
        {current.entries.map((entry) => (
          <li key={entry.id} className="flex items-center justify-between gap-3 bg-fin-surface px-4 py-3.5">
            <span className="flex min-w-0 flex-col gap-0.5">
              <span className="truncate text-fin-body font-semibold text-fin-fg">{entry.name || entry.description}</span>
              <span className="text-fin-meta font-medium text-fin-muted">{formatDayMonthYear(entry.date)}</span>
            </span>
            <span className="fin-num shrink-0 whitespace-nowrap text-fin-fg">{formatOutgoingMoney(entry.amountCents)}</span>
          </li>
        ))}
      </ul>
      {current.entries.length < current.total && (
        <Action
          variant="outline"
          size="sm"
          disabled={loadingMore}
          className="self-center"
          onClick={() => setRequest((value) => ({ ...value, page: current.page + 1 }))}
        >
          {t("finance.overview.loadMore")}
        </Action>
      )}
    </div>
  );
}
