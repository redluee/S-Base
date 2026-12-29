import { today } from "@backend/shared/dates";
import { serverApi } from "@/lib/server-api";
import { OverviewClient } from "./client";

export const metadata = { title: "Cashflow — S-Base" };

/** Anything else in the address is a mistake. */
const FIRST_YEAR = 2000;
const LAST_YEAR = 2100;

export default async function CashflowPage({ searchParams }: { searchParams: Promise<{ year?: string }> }) {
  const currentYear = Number(today().slice(0, 4));
  const asked = Number((await searchParams).year);
  const year = Number.isInteger(asked) && asked >= FIRST_YEAR && asked <= LAST_YEAR ? asked : currentYear;
  const [stats, invoices, tradeNames, clients, kor] = await Promise.all([
    serverApi.cashflow.dashboard(year),
    serverApi.cashflow.invoices.list(),
    serverApi.cashflow.tradeNames.list(),
    serverApi.cashflow.clients.list(),
    serverApi.cashflow.kor(),
  ]);
  return (
    <OverviewClient
      year={year}
      stats={stats}
      invoices={invoices}
      hasTradeName={tradeNames.length > 0}
      hasClient={clients.length > 0}
      korNotice={kor.notice}
    />
  );
}
