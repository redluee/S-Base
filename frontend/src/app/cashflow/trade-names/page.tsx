import { serverApi } from "@/lib/server-api";
import { TradeNamesClient } from "./client";

export const metadata = { title: "Handelsnamen — Cashflow" };

export default async function TradeNamesPage() {
  return <TradeNamesClient initialTradeNames={await serverApi.cashflow.tradeNames.list()} />;
}
