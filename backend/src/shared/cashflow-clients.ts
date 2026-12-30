import { parseDateString } from "./dates";

const DAY_MS = 86_400_000;
const HALF_LIFE_DAYS = 180;
const WEIGHTS = { invoices: 0.4, income: 0.3, lastInvoice: 0.2, added: 0.1 };

export interface RankedClient {
  name: string;
  createdAt: string;
  invoiceCount: number;
  stats: { income: number; lastInvoiceAt: number | null };
}

function recency(moment: number | null, now: number): number {
  if (moment === null) return 0;
  return 0.5 ** (Math.max(now - moment, 0) / DAY_MS / HALF_LIFE_DAYS);
}

export function byRelevance<T extends RankedClient>(clients: T[], now = Date.now()): T[] {
  const mostInvoices = Math.max(1, ...clients.map((client) => client.invoiceCount));
  const highestIncome = Math.max(1, ...clients.map((client) => client.stats.income));
  const relevance = (client: T) =>
    (WEIGHTS.invoices * client.invoiceCount) / mostInvoices +
    (WEIGHTS.income * Math.max(client.stats.income, 0)) / highestIncome +
    WEIGHTS.lastInvoice * recency(client.stats.lastInvoiceAt, now) +
    WEIGHTS.added * recency(parseDateString(client.createdAt).getTime(), now);
  return clients
    .map((client) => ({ client, score: relevance(client) }))
    .sort((a, b) => b.score - a.score || a.client.name.localeCompare(b.client.name, "nl"))
    .map(({ client }) => client);
}
