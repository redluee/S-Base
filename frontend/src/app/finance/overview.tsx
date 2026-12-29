"use client";

import { useEffect, useMemo, useState, type ReactNode } from "react";
import type { FinanceBreakdownDirection } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { formatCount, formatDayLabel, formatDayMonthYear, formatMoney, formatOutgoingMoney, formatSignedMoney } from "./lib/finance-format";
import { financeHistoryPoints, historyTransactionsByDate } from "./lib/finance-history";
import {
  chartEdgeLabels,
  dayChange,
  easeCubic,
  filledBalances,
  fitFigureSize,
  totalText,
} from "./lib/finance-overview";
import { activityScope, historyNotice, latestDataDate, missingBalanceAccounts } from "./lib/finance-overview-notices";
import { BalanceChart, type ScrubState } from "./balance-chart";
import { BreakdownSheet } from "./breakdown-sheet";
import { BudgetCard } from "./budget-card";
import { NoticeRow } from "./overview-notice";
import type { OverviewProps } from "./screen-types";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";
import { mixNumber, useTween } from "./use-tween";

export function Overview({ data, report, today, period, periodLabel, periodSelector, transactions }: OverviewProps) {
  const periodKey = `${report.startDate}:${report.endDate}`;
  const [scrub, setScrub] = useState<ScrubState & { key: string }>({ key: periodKey, active: false, index: 0 });
  const currentScrub = scrub.key === periodKey ? scrub : { key: periodKey, active: false, index: 0 };
  const [breakdown, setBreakdown] = useState<FinanceBreakdownDirection | null>(null);

  const points = useMemo(() => financeHistoryPoints(report.history, "total"), [report.history]);
  const values = useMemo(() => points.map((point) => point.value), [points]);
  const dates = useMemo(() => points.map((point) => point.date), [points]);
  const balances = useMemo(() => filledBalances(values), [values]);
  const accountIds = useMemo(() => data.accounts.map((account) => account.id), [data.accounts]);

  const scrubbing = currentScrub.active && balances !== null;
  const { load } = transactions;
  useEffect(() => {
    if (scrubbing) load();
  }, [scrubbing, load]);
  const sameRange = transactions.start === report.startDate && transactions.end === report.endDate;
  const entries = sameRange ? transactions.entries : null;
  const byDate = useMemo(() => (entries ? historyTransactionsByDate(entries, accountIds) : null), [entries, accountIds]);

  const endTotal = report.end.totalCents ?? balances?.[balances.length - 1] ?? null;
  const net = report.comparison.changeCents ?? report.activity?.netCents ?? null;
  const scope = activityScope(report);
  const shownTotal = useTween(endTotal ?? 0, 0, mixNumber, easeCubic);
  const shownNet = useTween(net ?? 0, 0, mixNumber, easeCubic);
  const shownIn = useTween(report.activity?.incomeCents ?? 0, 0, mixNumber, easeCubic);
  const shownOut = useTween(report.activity?.spendingCents ?? 0, 0, mixNumber, easeCubic);
  const budget = period.period === "month" ? report.budget ?? null : null;
  const shownBudget = useTween(budget?.remainingCents ?? 0, 0, mixNumber, easeCubic);

  const index = Math.min(currentScrub.index, Math.max(0, dates.length - 1));
  const dayNet = scrubbing ? dayChange(values, index, report.start.totalCents) : null;
  const eyebrow = scrubbing
    ? t("finance.overview.balanceOn", { date: formatDayLabel(dates[index]) })
    : report.endDate >= today
      ? t("finance.shell.totalBalance")
      : t("finance.overview.balanceOn", { date: formatDayMonthYear(report.endDate) });
  const total = scrubbing && balances ? totalText(balances[index]) : endTotal === null ? totalText(null) : totalText(shownTotal);
  const shownChange = scrubbing ? dayNet : net === null ? null : shownNet;
  const up = scrubbing ? (dayNet ?? 0) >= 0 : (net ?? 0) >= 0;
  const edges = chartEdgeLabels(period.period, report.startDate, report.endDate, today, t("finance.overview.today"));
  const over = (budget?.remainingCents ?? 0) < 0;
  const latest = latestDataDate(report.end, report.activity);
  const missing = missingBalanceAccounts(report.end);
  const history = historyNotice(balances !== null, data.observations, accountIds, report.endDate);

  function onScrub(next: number | null) {
    setScrub(next === null ? { key: periodKey, active: false, index } : { key: periodKey, active: true, index: next });
  }

  return (
    <div className="flex flex-wrap gap-7">
      <section aria-label={t("finance.overview.balanceSection")} className="flex min-w-0 flex-[999_1_560px] flex-col gap-5">
        <div className="@container flex flex-col gap-2.5">
          <p className="flex flex-wrap items-baseline gap-x-2.5 gap-y-1">
            <span className="fin-eyebrow text-fin-muted">{eyebrow}</span>
            {latest && !scrubbing && (
              <span className="text-fin-meta font-medium text-fin-muted">
                {t("finance.overview.latestData", { date: formatDayMonthYear(latest) })}
              </span>
            )}
          </p>
          <div className="flex flex-wrap items-end justify-between gap-x-3 gap-y-2">
            <p className="fin-num min-w-0 text-fin-hero whitespace-nowrap text-fin-strong" style={{ fontSize: fitFigureSize(total, "var(--text-fin-hero)") }}>
              {total}
            </p>
            {budget && (
              <div className="flex shrink-0 animate-[fin-fade_520ms_var(--ease-fin-out)_both] flex-col items-end gap-1 pb-1 text-right @max-[520px]:items-start @max-[520px]:text-left">
                <span className="fin-eyebrow-sm whitespace-nowrap text-fin-muted">
                  {t(over ? "finance.overview.budgetOver" : "finance.overview.budgetLeft")}
                </span>
                <span className={cx("fin-num text-fin-amount leading-none whitespace-nowrap", over ? "text-fin-danger" : "text-fin-accent")}>
                  {formatMoney(shownBudget)}
                </span>
              </div>
            )}
          </div>
          {shownChange !== null && (
            <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-fin-body font-semibold text-fin-fg">
              <svg viewBox="0 0 12 12" aria-hidden="true" className={cx("size-3", up ? "fill-fin-accent" : "fill-fin-muted")}>
                <polygon points={up ? "6,1 11,11 1,11" : "1,1 11,1 6,11"} />
              </svg>
              <span className="whitespace-nowrap tabular-nums">{formatSignedMoney(shownChange)}</span>
              <span className="font-medium text-fin-muted">{scrubbing ? t("finance.overview.thatDay") : periodLabel}</span>
            </div>
          )}
          {missing.length > 0 && (
            <NoticeRow tone="warn">{t("finance.overview.incomplete", { accounts: missing.join(", ") })}</NoticeRow>
          )}
        </div>

        {periodSelector}

        <BalanceChart
          points={points}
          periodKey={periodKey}
          startLabel={edges.start}
          endLabel={edges.end}
          scrub={{ active: scrubbing, index }}
          onScrub={onScrub}
          transactions={byDate}
          transactionsFailed={sameRange && !!transactions.error}
        />
        {history && (
          <NoticeRow>{t(history === "none" ? "finance.overview.noHistory" : "finance.overview.insufficientHistory")}</NoticeRow>
        )}
      </section>

      <section
        aria-label={t("finance.overview.breakdownSection")}
        className="flex min-w-0 flex-[1_1_360px] flex-col gap-3 self-end"
      >
        <div className="grid grid-cols-2 gap-3">
          <FlowCard
            label={t("finance.overview.incoming")}
            amount={scope ? formatSignedMoney(shownIn, { zero: "plus" }) : null}
            onOpen={() => setBreakdown("income")}
            decoration={<span aria-hidden="true" className="absolute -bottom-16 -left-11 size-[150px] rounded-full bg-fin-accent opacity-16" />}
          />
          <FlowCard
            label={t("finance.overview.outgoing")}
            amount={scope ? formatOutgoingMoney(shownOut) : null}
            onOpen={() => setBreakdown("spending")}
            decoration={<span aria-hidden="true" className="absolute -right-10 -bottom-14 size-32 bg-fin-out opacity-13" />}
          />
        </div>
        <NoticeRow>
          {scope
            ? t(scope.count === 1 ? "finance.overview.scopeOne" : "finance.overview.scope", {
                count: formatCount(scope.count),
                excluded: formatCount(scope.excluded),
              })
            : t("finance.overview.noActivity")}
        </NoticeRow>
        {budget && <BudgetCard budget={budget} date={report.endDate} today={today} />}
      </section>

      <BreakdownSheet
        direction={breakdown}
        onClose={() => setBreakdown(null)}
        start={report.startDate}
        end={report.endDate}
        periodLabel={periodLabel}
      />
    </div>
  );
}

function FlowCard({
  label,
  amount,
  onOpen,
  decoration,
}: {
  label: string;
  /** Formatted amount, or null when the period has no transactions (shown as unknown, not clickable). */
  amount: string | null;
  onOpen: () => void;
  decoration: ReactNode;
}) {
  const press = usePress(amount === null);
  const shell = "fin-focus relative flex w-full min-w-0 flex-col items-stretch gap-[22px] overflow-hidden rounded-fin-card bg-fin-surface px-4 pt-4 pb-[18px] text-left text-fin-fg @container";
  const body = (
    <>
      {decoration}
      <span className="relative flex min-h-8 items-center justify-between gap-2">
        <span className="fin-eyebrow truncate text-fin-label">{label}</span>
        {amount !== null && (
          <span aria-hidden="true" className="flex size-8 shrink-0 items-center justify-center rounded-full bg-fin-raised text-fin-muted @max-[160px]:hidden">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2.5} strokeLinecap="round" strokeLinejoin="round" className="size-4">
              <line x1="5" y1="12" x2="18" y2="12" />
              <polyline points="13,7 18,12 13,17" />
            </svg>
          </span>
        )}
      </span>
      {amount === null ? (
        <span className="relative text-fin-amount font-semibold text-fin-muted">{t("finance.overview.unknown")}</span>
      ) : (
        <span
          className="fin-num relative text-fin-amount whitespace-nowrap tracking-[-0.03em] text-fin-strong"
          style={{ fontSize: fitFigureSize(amount, "var(--text-fin-amount)") }}
        >
          {amount}
        </span>
      )}
    </>
  );
  if (amount === null) return <div className={shell}>{body}</div>;
  return (
    <button
      type="button"
      aria-haspopup="dialog"
      aria-label={`${t("finance.overview.openBreakdown", { type: label })}: ${amount}`}
      onClick={onOpen}
      {...mergePress(press, {})}
      className={cx("fin-press cursor-pointer", shell)}
    >
      {body}
    </button>
  );
}
