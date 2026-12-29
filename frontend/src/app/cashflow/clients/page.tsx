import { serverApi } from "@/lib/server-api";
import { ClientsClient } from "./client";

export const metadata = { title: "Klanten — Cashflow" };

export default async function ClientsPage() {
  const [clients, invoices] = await Promise.all([serverApi.cashflow.clients.list(), serverApi.cashflow.invoices.list()]);
  return <ClientsClient initialClients={clients} invoices={invoices} />;
}
