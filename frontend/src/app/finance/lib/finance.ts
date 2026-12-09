import type { FinancePeriod } from "@backend/types/finance";

/** Editable amount for an input: "-12,05" (ASCII minus, comma decimals, no grouping). */
export function moneyInput(cents: number): string {
  const absolute = Math.abs(cents);
  return `${cents < 0 ? "-" : ""}${Math.floor(absolute / 100)},${String(absolute % 100).padStart(2, "0")}`;
}

export function parseMoney(input: string): number {
  const value = input.trim();
  if (!/^-?\d+(?:[.,]\d{1,2})?$/.test(value))
    throw new Error("finance.invalidMoney");
  const [whole, fractional = ""] = value.replace(/^-/, "").split(/[.,]/);
  const amount =
    (Number(whole) * 100 + Number(fractional.padEnd(2, "0"))) *
    (value.startsWith("-") ? -1 : 1);
  if (!Number.isSafeInteger(amount) || Math.abs(amount) > 1_000_000_000_000)
    throw new Error("finance.invalidMoney");
  return amount;
}

export function financePeriodEnd(period: FinancePeriod, date: string, today: string): string {
  if (period === "all") return today;
  if (period === "custom") return date > today ? today : date;
  const year = Number(date.slice(0, 4));
  const month = Number(date.slice(5, 7));
  const end = period === "year"
    ? `${year}-12-31`
    : `${date.slice(0, 7)}-${new Date(Date.UTC(year, month, 0)).getUTCDate()}`;
  return end > today ? today : end;
}
