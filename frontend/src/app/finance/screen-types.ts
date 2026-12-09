import type { ReactNode } from "react";
import type { FinanceDashboard, FinanceData, FinanceSubscriptions } from "@backend/types/finance";
import type { FinancePeriodSelection } from "./lib/finance-period";
import type { FinanceTab } from "./lib/finance-tabs";
import type { FinanceTransactionsState } from "./use-finance-transactions";

export type { FinanceTransactionsState };

/** Everything the shell (client.tsx) hands to every screen. */
export interface FinanceScreenProps {
  data: FinanceData;
  /** Dashboard for the selected period (Overview/Activity period; other screens may ignore it). Stays on the previous period while the next one loads. */
  report: FinanceDashboard;
  subscriptions: FinanceSubscriptions;
  /** Amsterdam calendar date, YYYY-MM-DD. */
  today: string;
  /** Earliest known data date (YYYY-MM-DD), used for period bounds and "Alles" labels. */
  earliest: string;
  /** True while any shell request (data, report or subscriptions) is in flight (data stays visible). */
  loading: boolean;
  /** Reloads data, report and subscriptions and invalidates the transaction cache. Rejects on failure (the shell shows the error). */
  refresh: () => Promise<void>;
  /** Reloads only `financeApi.data()` (accounts, observations, settings). Rejects on failure. */
  refreshData: () => Promise<void>;
  /** Reloads only the dashboard for the selected period. Rejects on failure. */
  refreshReport: () => Promise<void>;
  /** Reloads only `financeApi.subscriptions()`. Rejects on failure. */
  refreshSubscriptions: () => Promise<void>;
  /** Transactions of the report's range (shared cache; call `transactions.load()` when you need them). */
  transactions: FinanceTransactionsState;
  /** Drops every cached transaction range; mounted screens that depend on `transactions.load` reload. Call after imports, transaction or subscription edits. */
  invalidateTransactions: () => void;
  /** Shows the global toast, e.g. toast(t("finance.accounts.renamed", { name })). */
  toast: (message: string) => void;
  /** Switches screen (pushes ?tab=). */
  goTo: (tab: FinanceTab) => void;
}

/** Overview and Activity share the period selection kept in the shell. */
export interface FinancePeriodScreenProps extends FinanceScreenProps {
  period: FinancePeriodSelection;
  /** Human label of the selected period ("december 2026", "2026", "jan 2023 – vandaag", "3 – 9 okt 2026"). */
  periodLabel: string;
  /** Ready-made <PeriodSelector/> bound to the shell state. Place it where the design puts it. */
  periodSelector: ReactNode;
}

export type OverviewProps = FinancePeriodScreenProps;
export type ActivityProps = FinancePeriodScreenProps;
export type SubscriptionsProps = FinanceScreenProps;
export type AccountsProps = FinanceScreenProps;
export interface SettingsProps extends FinanceScreenProps {
  /** Deletes all finance data (financeApi.reset) and reloads; the shell then shows the empty screen. Rejects on failure. */
  wipe: () => Promise<void>;
}
