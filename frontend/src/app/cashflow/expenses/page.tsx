import { serverApi } from "@/lib/server-api";
import { ExpensesClient } from "./client";

export const metadata = { title: "Uitgaven — Cashflow" };

export default async function ExpensesPage() {
  const [expenses, tradeNames] = await Promise.all([
    serverApi.cashflow.expenses.list(),
    serverApi.cashflow.tradeNames.list(),
  ]);
  return <ExpensesClient initialExpenses={expenses} tradeNames={tradeNames} />;
}
