import { roundToCents, sumAmounts } from "@backend/shared/cashflow";
import { parseDateString, today } from "@backend/shared/dates";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount, formatDate, formatEuro, formatPrice } from "../cashflow-format";
import type { Tone } from "../list-row";

type Owing = Pick<CashflowClient, "totalOpen" | "totalOverdue">;

/**
 * What a client still has to pay, or gets back when it is below zero. What is late is also open, so `open` is only there
 * when it is another amount.
 */
export function owedBy({ totalOpen, totalOverdue }: Owing): { late: string | null; open: string | null } {
  const late = roundToCents(totalOverdue);
  const open = roundToCents(totalOpen);
  return {
    late: late > 0 ? formatEuro(late) : null,
    open: open !== 0 && open !== Math.max(late, 0) ? formatEuro(open) : null,
  };
}

/** What matters most about a client, for its row in the list. What needs attention is all there. */
export function clientSummary(client: Owing & Pick<CashflowClient, "invoiceCount" | "address" | "email">): { meta: string; metaTone: Tone } {
  const { late, open } = owedBy(client);
  // Without an address the invoice is not complete, so that needs a look before what is only open.
  const noAddress = !client.address?.trim();
  if (late) {
    return { meta: t(noAddress ? "cashflow.amountOverdueNoAddress" : "cashflow.amountOverdue", { total: late }), metaTone: "danger" };
  }
  if (noAddress) return { meta: t(client.email ? "cashflow.addressMissing" : "cashflow.addressAndEmailMissing"), metaTone: "danger" };
  if (open) return { meta: t("cashflow.amountOpen", { total: open }), metaTone: "quiet" };
  if (client.invoiceCount === 0) return { meta: t("cashflow.noInvoicesYet"), metaTone: "quiet" };
  return { meta: formatCount("cashflow.invoiceCount", client.invoiceCount), metaTone: "quiet" };
}

/** On the right of a client: what it brought in and when that last happened, or what is planned while nothing came in. */
export function clientIncome({ stats }: Pick<CashflowClient, "stats">, now = new Date()): { value?: string; note?: string } {
  const planned = sumAmounts(stats.years.map((entry) => entry.planned));
  if (stats.income === 0 && planned > 0) return { value: formatEuro(planned), note: t("cashflow.plannedNote") };
  const isThisYear = stats.lastInvoiceAt !== null && today(new Date(stats.lastInvoiceAt)).slice(0, 4) === today(now).slice(0, 4);
  return {
    value: stats.income === 0 ? undefined : formatEuro(stats.income),
    note: stats.lastInvoiceAt === null ? undefined : t("cashflow.lastInvoiceOn", { date: formatDate(stats.lastInvoiceAt, isThisYear ? "day" : "short") }),
  };
}

export const rateText = (rate: number) => `${formatPrice(rate)} ${t("per uur")}`;
export const termText = (days: number) => formatCount("cashflow.dayCount", days);

/** Since the first invoice or since it was added, whichever is earlier: a client can be added long after the work began. */
export function clientSince({ createdAt, stats }: Pick<CashflowClient, "createdAt" | "stats">): string {
  const added = Number(today(parseDateString(createdAt)).slice(0, 4));
  return String(Math.min(added, ...stats.years.map((entry) => entry.year)));
}
