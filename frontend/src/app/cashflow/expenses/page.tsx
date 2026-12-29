import { serverApi } from "@/lib/server-api";
import { ExpensesClient } from "./client";

export default async function ExpensesPage({ searchParams }: { searchParams: Promise<{ year?: string }> }) {
  const requested = Number((await searchParams).year);
  const year = Number.isInteger(requested) && requested >= 1900 && requested <= 2100 ? requested : new Date().getFullYear();
  const [items, tradeNames] = await Promise.all([
    serverApi.cashflow.expenses.list({ year }),
    serverApi.cashflow.tradeNames.list(),
  ]);
  return <ExpensesClient initialItems={items} initialYear={year} tradeNames={tradeNames} />;
}
