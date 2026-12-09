"use client";

import { today as calendarToday } from "@backend/shared/dates";
import { Suspense, useCallback, useEffect, useRef, useState, type CSSProperties } from "react";
import { useSearchParams } from "next/navigation";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import {
  earliestFinanceDate,
  initialPeriodSelection,
  periodLabel,
  periodQuery,
  type FinancePeriodSelection,
} from "./lib/finance-period";
import { formatDayMonthYear } from "./lib/finance-format";
import { financeTabDirection, financeTabHref, parseFinanceTab, type FinanceTab } from "./lib/finance-tabs";
import { Action, Notice, errorText } from "./ui";
import { FinanceProgress, FinanceSkeleton } from "./loading-state";
import { BottomNav } from "./bottom-nav";
import { PeriodSelector } from "./period-selector";
import { Toast, useToast } from "./toast";
import { ShapeIcon } from "./shapes";
import type { FinanceScreenProps } from "./screen-types";
import { useFinanceTransactions } from "./use-finance-transactions";
import { Overview } from "./overview";
import { Activity } from "./activity";
import { Subscriptions } from "./subscriptions";
import { Accounts } from "./accounts";
import { Settings } from "./settings";

export function FinanceClient() {
  return (
    <Suspense fallback={<FinanceSkeleton />}>
      <FinanceContent />
    </Suspense>
  );
}

function FinanceContent() {
  const searchParams = useSearchParams();
  const tab = parseFinanceTab(searchParams.get("tab"));
  const [shownTab, setShownTab] = useState(tab);
  const [direction, setDirection] = useState<1 | -1>(1);
  if (tab !== shownTab) {
    setDirection(financeTabDirection(shownTab, tab));
    setShownTab(tab);
  }
  const goTo = useCallback((value: FinanceTab) => {
    window.history.pushState(null, "", financeTabHref(value));
    window.scrollTo({ top: 0 });
  }, []);

  const [today] = useState(() => calendarToday());
  const [selection, setSelection] = useState<FinancePeriodSelection>(() => initialPeriodSelection(calendarToday()));
  const [wiped, setWiped] = useState(false);
  const { show: toast, toast: toastState } = useToast();

  const { period, date, start } = periodQuery(selection, today);
  const fetchReport = useCallback(() => financeApi.dashboard(period, date, start), [period, date, start]);
  const dataResource = useResource(financeApi.data);
  const subscriptionsResource = useResource(financeApi.subscriptions);
  const reportResource = useResource(fetchReport);
  const data = dataResource.value;
  const report = reportResource.value;
  const subscriptions = subscriptionsResource.value;
  const loading = dataResource.loading || reportResource.loading || subscriptionsResource.loading;
  const error = dataResource.error || reportResource.error || subscriptionsResource.error;
  const refreshData = dataResource.reload;
  const refreshReport = reportResource.reload;
  const refreshSubscriptions = subscriptionsResource.reload;

  const { transactions, invalidate: invalidateTransactions } = useFinanceTransactions(
    report?.startDate ?? "",
    report?.endDate ?? "",
  );

  const refresh = useCallback(async () => {
    invalidateTransactions();
    await Promise.all([refreshData(), refreshReport(), refreshSubscriptions()]);
  }, [invalidateTransactions, refreshData, refreshReport, refreshSubscriptions]);

  const wipeInProgress = useRef(false);
  const wipe = useCallback(async () => {
    if (wipeInProgress.current) return;
    wipeInProgress.current = true;
    try {
      await financeApi.reset();
      setWiped(true);
      toast(t("finance.settings.resetSuccess"));
      await refresh();
    } finally {
      wipeInProgress.current = false;
    }
  }, [refresh, toast]);

  const earliest = data ? earliestFinanceDate(data, today) : today;
  const todayLabel = formatDayMonthYear(today);

  if (!data || !report || !subscriptions) {
    return (
      <div className="flex flex-col gap-7" aria-busy={loading}>
        <FinanceHeader todayLabel={todayLabel} loading={false} />
        {error ? <LoadError error={error} loading={loading} onRetry={refresh} /> : <FinanceSkeleton />}
      </div>
    );
  }

  const empty = data.accounts.length === 0 && tab !== "settings";
  const base: FinanceScreenProps = {
    data,
    report,
    subscriptions,
    today,
    earliest,
    loading,
    refresh,
    refreshData,
    refreshReport,
    refreshSubscriptions,
    transactions,
    invalidateTransactions,
    toast,
    goTo,
  };
  const periodProps = {
    ...base,
    period: selection,
    periodLabel: periodLabel(selection, earliest, t("finance.period.today")),
    periodSelector: <PeriodSelector value={selection} onChange={setSelection} today={today} earliest={earliest} />,
  };

  return (
    <div className="flex flex-col gap-7" aria-busy={loading}>
      <FinanceHeader todayLabel={todayLabel} loading={loading} />
      {error && <LoadError error={error} loading={loading} onRetry={refresh} />}
      <div key={tab} style={{ "--fin-dir": direction } as CSSProperties} className="animate-fin-screen">
        {empty ? (
          <EmptyScreen wiped={wiped} onImport={() => goTo("settings")} />
        ) : (
          <>
            {tab === "overview" && <Overview {...periodProps} />}
            {tab === "activity" && <Activity {...periodProps} />}
            {tab === "subscriptions" && <Subscriptions {...base} />}
            {tab === "accounts" && <Accounts {...base} />}
            {tab === "settings" && <Settings {...base} wipe={wipe} />}
          </>
        )}
      </div>
      <BottomNav current={tab} onSelect={goTo} />
      <Toast toast={toastState} />
    </div>
  );
}

/** Loads one shell resource whenever `fetcher` changes; keeps the last value while reloading and drops stale responses. */
function useResource<T>(fetcher: () => Promise<T>) {
  const [state, setState] = useState<{ value: T | null; loading: boolean; error: string }>({
    value: null,
    loading: true,
    error: "",
  });
  const revision = useRef(0);
  const reload = useCallback(async () => {
    const current = ++revision.current;
    setState((value) => ({ ...value, loading: true, error: "" }));
    try {
      const value = await fetcher();
      if (current === revision.current) setState({ value, loading: false, error: "" });
    } catch (error) {
      if (current === revision.current) setState((value) => ({ ...value, loading: false, error: errorText(error) }));
      throw error;
    }
  }, [fetcher]);

  useEffect(() => {
    let active = true;
    const tracker = revision;
    void Promise.resolve()
      .then(() => {
        if (active) return reload();
      })
      .catch(() => {});
    return () => {
      active = false;
      tracker.current++;
    };
  }, [reload]);

  return { ...state, reload };
}

function FinanceHeader({ todayLabel, loading }: { todayLabel: string; loading: boolean }) {
  return (
    <header className="relative flex items-center justify-between gap-4">
      <div className="flex items-center gap-2.5">
        <span aria-hidden="true" className="size-3 rounded-full bg-fin-accent shadow-fin-halo" />
        <h1 className="font-fin-display text-xl font-bold tracking-[-0.01em] text-fin-fg">{t("finance.shell.title")}</h1>
      </div>
      <p className="text-sm font-medium text-fin-muted">{todayLabel}</p>
      <FinanceProgress active={loading} />
    </header>
  );
}

function LoadError({ error, loading, onRetry }: { error: string; loading: boolean; onRetry: () => Promise<void> }) {
  return (
    <div className="flex flex-col items-start gap-3">
      <Notice error>
        {error} {t("finance.reloadHelp")}
      </Notice>
      <Action variant="outline" size="sm" disabled={loading} onClick={() => void onRetry().catch(() => { })}>
        {t("finance.retry")}
      </Action>
    </div>
  );
}

function EmptyScreen({ wiped, onImport }: { wiped: boolean; onImport: () => void }) {
  return (
    <div className="flex min-h-[60vh] items-center justify-center px-8 pt-8 pb-28">
      <div className="flex max-w-[340px] flex-col items-center gap-[18px] text-center">
        <ShapeIcon shape="thinRing" className="size-[88px] text-fin-line" />
        <h2 className="font-fin-display text-fin-figure text-fin-strong">
          {t(wiped ? "finance.empty.wipedTitle" : "finance.empty.title")}
        </h2>
        <p className="text-fin-body text-fin-subtle">{t(wiped ? "finance.empty.wipedHelp" : "finance.empty.help")}</p>
        <Action variant="outline" onClick={onImport}>{t("finance.empty.action")}</Action>
      </div>
    </div>
  );
}
