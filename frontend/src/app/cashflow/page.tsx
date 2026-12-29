import { today } from "@backend/shared/dates";
import { serverApi } from "@/lib/server-api";
import { OverviewClient } from "./client";

export const metadata = { title: "Cashflow — S-Base" };

export default async function CashflowPage({ searchParams }: { searchParams: Promise<{ year?: string }> }) {
  const currentYear = Number(today().slice(0, 4));
  const asked = Number((await searchParams).year);
  const year = Number.isInteger(asked) && asked >= 2000 && asked <= currentYear + 1 ? asked : currentYear;
  const [stats, invoices, tradeNames, clients] = await Promise.all([
    serverApi.cashflow.dashboard(year),
    serverApi.cashflow.invoices.list(),
    serverApi.cashflow.tradeNames.list(),
    serverApi.cashflow.clients.list(),
  ]);
  return (
    <OverviewClient
      year={year}
      stats={stats}
      invoices={invoices}
      hasTradeName={tradeNames.length > 0}
      hasClient={clients.length > 0}
    />
  );
}
