export const FINANCE_IMPORT_MAX_BYTES = 2 * 1024 * 1024;

export const FINANCE_ACCOUNT_NAME_MAX_LENGTH = 30;
export const FINANCE_TRANSACTION_PAGE_SIZE_MAX = 1000;
export const FINANCE_CUSTOM_PERIOD_MIN_DAYS = 7;

export function financeCounterpartyName(name: string): string {
  return name.trim().replace(/\s+/g, " ").toLowerCase();
}

export function financePeriodDays(start: string, end: string): number {
  return Math.round((Date.parse(`${end}T00:00:00Z`) - Date.parse(`${start}T00:00:00Z`)) / 86_400_000) + 1;
}

export function isFinanceCustomPeriodLongEnough(start: string, end: string): boolean {
  return financePeriodDays(start, end) >= FINANCE_CUSTOM_PERIOD_MIN_DAYS;
}

export const financeAccountIcons = [
  "piggy",
  "cap",
  "coin",
  "note",
  "invoice",
  "hand",
  "wallet",
  "card",
  "house",
  "case",
] as const;
export type FinanceAccountIcon = (typeof financeAccountIcons)[number];

export const financeAccountColors = ["green", "lime", "yellow", "orange", "pink", "violet", "blue", "cyan"] as const;
export type FinanceAccountColor = (typeof financeAccountColors)[number];
export function isFinanceAccountIcon(value: unknown): value is FinanceAccountIcon {
  return financeAccountIcons.includes(value as FinanceAccountIcon);
}
export function isFinanceAccountColor(value: unknown): value is FinanceAccountColor {
  return financeAccountColors.includes(value as FinanceAccountColor);
}

export function financeAccountAppearance(account: {
  icon?: FinanceAccountIcon | null;
  color?: FinanceAccountColor | null;
  type: string;
}): { icon: FinanceAccountIcon; color: FinanceAccountColor } {
  const fallback =
    account.type === "savings"
      ? ({ icon: "piggy", color: "violet" } as const)
      : account.type === "current"
        ? ({ icon: "wallet", color: "green" } as const)
        : ({ icon: "card", color: "blue" } as const);
  return { icon: account.icon ?? fallback.icon, color: account.color ?? fallback.color };
}

export const financeTransactionMethods = [
  "transferForm",
  "terminal",
  "misc",
  "branchTransfer",
  "cashMachine",
  "ideal",
  "wero",
  "directDebit",
  "onlineBanking",
  "branchWithdrawal",
  "transfer",
  "deposit",
] as const;
export type FinanceTransactionMethod = (typeof financeTransactionMethods)[number];
