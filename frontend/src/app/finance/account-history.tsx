"use client";

import { useMemo } from "react";
import type { FinanceDashboard } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { BalanceChart } from "./balance-chart";
import { financeAccountSeries } from "./lib/finance-accounts";
import { formatDayMonthYear } from "./lib/finance-format";
import { Action, Notice } from "./ui";

/** Expanded part of an account card: the account's daily balance over all time (scrubbable, no transaction list). */
export function AccountHistory({
  accountId,
  name,
  report,
  error,
  retry,
}: {
  accountId: number;
  name: string;
  report: FinanceDashboard | null;
  error: string | null;
  retry: () => void;
}) {
  const series = useMemo(() => (report ? financeAccountSeries(report.history, accountId) : null), [report, accountId]);

  if (error && !report)
    return (
      <div className="flex flex-col items-start gap-3 pb-2">
        <Notice error>{error}</Notice>
        <Action variant="secondary" size="sm" onClick={retry}>
          {t("finance.retry")}
        </Action>
      </div>
    );
  if (!report)
    return (
      <p role="status" className="flex aspect-[5/3] items-center justify-center text-fin-meta text-fin-muted">
        {t("finance.accounts.historyLoading")}
      </p>
    );
  if (!series) return <p className="pb-3 text-fin-meta text-fin-muted">{t("finance.accounts.historyEmpty")}</p>;
  return (
    <div className="pb-2">
      <BalanceChart
        points={series}
        periodKey={`${accountId}`}
        startLabel={formatDayMonthYear(series[0].date)}
        endLabel={formatDayMonthYear(series[series.length - 1].date)}
        label={name}
      />
    </div>
  );
}
