import { serverApi } from "@/lib/server-api";
import { ClientsClient } from "./client";

export const metadata = { title: "Klanten — Cashflow" };

export default async function ClientsPage() {
  return <ClientsClient initialClients={await serverApi.cashflow.clients.list()} />;
}
