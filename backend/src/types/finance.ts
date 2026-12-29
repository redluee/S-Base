import type { FinanceAccountColor, FinanceAccountIcon, FinanceTransactionMethod } from "../shared/finance";

export type FinanceAccountType = "current" | "savings";
export type FinancePeriod = "month" | "year" | "all" | "custom";
export interface FinanceObservation {
  id: number;
  accountId: number;
  date: string;
  balanceCents: number;
}
export interface FinanceAccount {
  id: number;
  name: string;
  originalName?: string;
  icon?: FinanceAccountIcon | null;
  color?: FinanceAccountColor | null;
  bank: string | null;
  type: FinanceAccountType;
  openingDate: string;
  archived: boolean;
}
export interface FinanceAccountAppearanceInput {
  name: string | null;
  icon: FinanceAccountIcon | null;
  color: FinanceAccountColor | null;
}
export type FinanceBalanceAccount = Omit<FinanceAccount, "type"> & {
  type: FinanceAccountType | "untracked";
  inferred?: boolean;
};
export interface FinanceData {
  monthlyBudgetCents: number | null;
  accounts: FinanceAccount[];
  observations: FinanceObservation[];
  today: string;
}
export interface FinanceSnapshot {
  date: string;
  totalCents: number | null;
  savingsCents: number | null;
  complete: boolean;
  mixedDates: boolean;
  known: number;
  expected: number;
  accounts: (FinanceBalanceAccount & {
    balanceCents: number | null;
    lastDate: string | null;
  })[];
}
export interface FinanceComparison {
  changeCents: number | null;
  percent: number | null;
  reason: "insufficient" | "coverage" | "cohort" | "zero" | null;
}
export interface FinanceDashboard {
  budget?: { month: string; limitCents: number; spendingCents: number; remainingCents: number } | null;
  startDate: string;
  endDate: string;
  start: FinanceSnapshot;
  end: FinanceSnapshot;
  comparison: FinanceComparison;
  savingsComparison: FinanceComparison;
  history: FinanceSnapshot[];
  activity?: FinanceActivity;
}

export type FinanceImportOrder = "descending" | "ascending";
export type FinanceImportFormat = "ing-csv" | "camt053";
export interface FinanceImportSource {
  bank?: string | null;
  sourceKey: string;
  label: string;
  suggestedType?: FinanceAccountType;
  reconstructedRowCount?: number;
  matchedAccountId?: number;
  suggestedName?: string;
  needsBalance?: boolean;
  firstDate?: string;
  lastDate?: string;
  rowCount: number;
  balances: { date: string; balanceCents: number }[];
}
export interface FinanceImportPreview {
  format: FinanceImportFormat;
  sources: FinanceImportSource[];
  rowCount: number;
}
export interface FinanceImportSelection {
  sourceKey: string;
  accountId?: number;
  newAccount?: { name: string; type: FinanceAccountType };
  extendOpening: boolean;
  entries: { date: string; expectedCents: number | null }[];
}
export interface FinanceImportResult {
  createdAccounts: number;
  inserted: number;
  updated: number;
  unchanged: number;
  transactionsInserted: number;
  transactionsRemoved: number;
}

export interface FinanceTransaction {
  id: number;
  accountId: number;
  date: string;
  amountCents: number;
  name: string;
  description: string;
  internalTransfer: boolean;
  automaticTransfer: boolean;
  counterpartyAccountId?: number;
  method?: FinanceTransactionMethod;
}
export interface FinanceActivity {
  incomeCents: number;
  spendingCents: number;
  netCents: number;
  transactionCount: number;
  excludedCount: number;
  coverage: { accountId: number; firstDate: string; lastDate: string }[];
  accounts: { accountId: number; incomeCents: number; spendingCents: number }[];
}
export type FinanceBreakdownDirection = "income" | "spending";
export interface FinanceBreakdownTransaction {
  id: number;
  accountId: number;
  date: string;
  amountCents: number;
  name: string;
  description: string;
}
export interface FinanceBreakdownGroup {
  key: string;
  name: string;
  iban: string | null;
  totalCents: number;
  count: number;
  lastDate: string;
  transactions: FinanceBreakdownTransaction[];
}
export interface FinanceBreakdown {
  direction: FinanceBreakdownDirection;
  startDate: string;
  endDate: string;
  totalCents: number;
  transactionCount: number;
  groups: FinanceBreakdownGroup[];
}
export interface FinanceTransactionPage {
  entries: FinanceTransaction[];
  total: number;
  page: number;
  pageSize: number;
}

export type FinanceSubscriptionCadence =
  | "weekly"
  | "fortnightly"
  | "fourWeekly"
  | "monthly"
  | "quarterly"
  | "yearly"
  | "irregular";
export interface FinanceSubscription {
  id: string;
  sourceKeys: string[];
  accountIds: number[];
  accountId: number;
  name: string;
  cadence: FinanceSubscriptionCadence;
  paymentCents: number;
  monthlyCents: number;
  yearlyCents: number;
  totalCents: number;
  paymentCount: number;
  firstDate: string;
  lastDate: string;
  active: boolean;
  inactive: boolean;
}
export interface FinanceSubscriptions {
  entries: FinanceSubscription[];
  monthlyCents: number;
  yearlyCents: number;
  totalCents: number;
  asOf: string;
  lastImportedDate: string | null;
}
