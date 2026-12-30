import { sumAmounts } from "@backend/shared/cashflow";
import { byRelevance } from "@backend/shared/cashflow-clients";
import type { CashflowClient } from "@/lib/api";

type WithStats = Pick<CashflowClient, "stats">;

/** What every client paid in one year, without btw, the highest first. While nobody did: what is planned for that year. */
export function broughtIn<Client extends WithStats>(clients: Client[], year: number): { isPlanned: boolean; amounts: { client: Client; amount: number }[] } {
  const amountsOf = (part: "paid" | "planned") =>
    clients
      .map((client) => ({ client, amount: client.stats.years.find((entry) => entry.year === year)?.[part] ?? 0 }))
      .filter(({ amount }) => amount > 0)
      .sort((a, b) => b.amount - a.amount);
  const paid = amountsOf("paid");
  return paid.length > 0 ? { isPlanned: false, amounts: paid } : { isPlanned: true, amounts: amountsOf("planned") };
}

/** The part of all income that comes from this client, in whole percents. Null while there is nothing to divide. */
export function shareOf({ stats }: WithStats, all: WithStats[]): number | null {
  const total = sumAmounts(all.map((client) => Math.max(client.stats.income, 0)));
  return total > 0 && stats.income > 0 ? Math.round((stats.income / total) * 100) : null;
}

/** How long clients take to pay on average, each invoice counting as much as the others. Null while nobody paid. */
export function averageDaysToPay(clients: WithStats[]): number | null {
  const paying = clients.flatMap(({ stats }) => (stats.daysToPay === null ? [] : [{ days: stats.daysToPay, count: stats.paidCount }]));
  const count = paying.reduce((sum, entry) => sum + entry.count, 0);
  return count === 0 ? null : Math.round(paying.reduce((sum, entry) => sum + entry.days * entry.count, 0) / count);
}

export const CLIENT_SORTS = ["relevance", "income", "lastInvoice", "added", "name"] as const;
export type ClientSort = (typeof CLIENT_SORTS)[number];
export const clientSortOf = (value: string): ClientSort => CLIENT_SORTS.find((sort) => sort === value) ?? "relevance";

export function sortClients(clients: CashflowClient[], sort: ClientSort): CashflowClient[] {
  if (sort === "relevance") return byRelevance(clients);
  const byName = (a: CashflowClient, b: CashflowClient) => a.name.localeCompare(b.name, "nl");
  const orders = {
    income: (a: CashflowClient, b: CashflowClient) => b.stats.income - a.stats.income,
    lastInvoice: (a: CashflowClient, b: CashflowClient) => (b.stats.lastInvoiceAt ?? 0) - (a.stats.lastInvoiceAt ?? 0),
    added: (a: CashflowClient, b: CashflowClient) => b.createdAt.localeCompare(a.createdAt) || b.id - a.id,
    name: byName,
  };
  return clients.toSorted((a, b) => orders[sort](a, b) || byName(a, b));
}
