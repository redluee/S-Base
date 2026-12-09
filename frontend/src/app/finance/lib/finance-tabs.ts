export const financeTabs = ["overview", "activity", "subscriptions", "accounts", "settings"] as const;
export type FinanceTab = (typeof financeTabs)[number];

const legacyTabs = new Map<string, FinanceTab>([
  ["transactions", "activity"],
  ["import", "settings"],
]);

export function parseFinanceTab(value: string | null): FinanceTab {
  if (!value) return "overview";
  if ((financeTabs as readonly string[]).includes(value)) return value as FinanceTab;
  return legacyTabs.get(value) ?? "overview";
}

export function financeTabHref(tab: FinanceTab): string {
  return tab === "overview" ? "/finance" : `/finance?tab=${tab}`;
}

export function financeTabDirection(from: FinanceTab, to: FinanceTab): 1 | -1 {
  return financeTabs.indexOf(to) >= financeTabs.indexOf(from) ? 1 : -1;
}
