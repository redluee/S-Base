import { APP_TIME_ZONE } from "@backend/shared/dates";
import { t } from "@/lib/lang";

const euro = new Intl.NumberFormat("nl-NL", { style: "currency", currency: "EUR" });
const wholeNumber = new Intl.NumberFormat("nl-NL", { maximumFractionDigits: 0 });

export function formatEuro(amount: number): string {
  return euro.format(amount);
}

const price = new Intl.NumberFormat("nl-NL", { style: "currency", currency: "EUR", maximumFractionDigits: 4 });

/** A price per hour, kilometre or piece, which can be finer than a cent: "€ 0,225". */
export function formatPrice(amount: number): string {
  return price.format(amount);
}

/** For the scale of a chart, where cents are noise: "2.000". */
export function formatWhole(amount: number): string {
  return wholeNumber.format(amount);
}

/** "1 factuur" or "2 facturen": a text key, with its singular under the same key ending in "One". */
export function formatCount(key: string, count: number, values: Record<string, string> = {}): string {
  return t(count === 1 ? `${key}One` : key, { ...values, count: String(count) });
}

const DATE_STYLES = {
  long: { day: "numeric", month: "long", year: "numeric" },
  short: { day: "numeric", month: "short", year: "numeric" },
  day: { day: "numeric", month: "short" },
} satisfies Record<string, Intl.DateTimeFormatOptions>;

export function formatDate(
  timestamp: number | null | undefined,
  style: keyof typeof DATE_STYLES = "short",
  empty = "—",
): string {
  if (!timestamp) return empty;
  return new Date(timestamp).toLocaleDateString("nl-NL", { ...DATE_STYLES[style], timeZone: APP_TIME_ZONE });
}

/** "december 2026" for the key "2026-12". */
export function formatMonth(month: string): string {
  return new Date(`${month}-01T12:00:00Z`).toLocaleDateString("nl-NL", {
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  });
}

/**
 * Reads a typed amount the Dutch way: "1.234,56", "24,20" and "24.20" all work. Null when it is not a number.
 * A single dot followed by three digits groups thousands ("1.250"), unless the number starts with a zero.
 * The sign between the thousands is never the one for the decimals. A minus in front is fine: a credit line is below zero.
 */
export function parseAmount(text: string): number | null {
  const typed = text.replace(/[\s€]/g, "").replace("−", "-");
  if (typed.startsWith("-")) {
    const amount = typed[1] === "-" ? null : parseAmount(typed.slice(1));
    return amount === null ? null : 0 - amount;
  }
  if (!/^\d*(?:[.,]\d+)*[.,]?$/.test(typed) || !/\d/.test(typed)) return null;
  const decimalAt = Math.max(typed.lastIndexOf(","), typed.lastIndexOf("."));
  if (decimalAt === -1) return Number(typed);
  const groupsThousands = typed[decimalAt] === "." && /^[1-9]\d{0,2}(?:\.\d{3})+$/.test(typed);
  if (groupsThousands) return Number(typed.replaceAll(".", ""));
  const whole = typed.slice(0, decimalAt);
  const grouped = typed[decimalAt] === "," ? /^\d{1,3}(?:\.\d{3})+$/ : /^\d{1,3}(?:,\d{3})+$/;
  if (/[.,]/.test(whole) && !grouped.test(whole)) return null;
  return Number(`${whole.replace(/[.,]/g, "") || "0"}.${typed.slice(decimalAt + 1) || "0"}`);
}

/** The text of an amount in a field: "82,50", "75", "0,225" or, for a quantity, "7,5". */
export function amountText(value: number | "" | null | undefined, kind: "money" | "quantity" = "money"): string {
  if (value === "" || value === null || value === undefined) return "";
  const cents = value.toFixed(2);
  const showsCents = kind === "money" && !Number.isInteger(value) && Number(cents) === value;
  return (showsCents ? cents : String(value)).replace(".", ",");
}
