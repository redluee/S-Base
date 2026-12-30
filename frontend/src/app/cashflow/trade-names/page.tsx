import { serverApi } from "@/lib/server-api";
import { BusinessClient } from "./client";

export const metadata = { title: "Mijn bedrijf — Cashflow" };

export default async function BusinessPage() {
  const [tradeNames, kor] = await Promise.all([serverApi.cashflow.tradeNames.list(), serverApi.cashflow.kor.status()]);
  return <BusinessClient initialTradeNames={tradeNames} kor={kor} />;
}
