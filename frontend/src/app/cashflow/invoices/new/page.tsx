import { dataKey } from "@/lib/data-key";
import { pageId } from "@/lib/page-id";
import { notFoundOn404, serverApi } from "@/lib/server-api";
import { InvoiceFormClient } from "./client";

interface Query {
  edit?: string;
  clientId?: string;
  projectId?: string;
}

export async function generateMetadata({ searchParams }: { searchParams: Promise<Query> }) {
  return { title: (await searchParams).edit ? "Factuur bewerken — Cashflow" : "Nieuwe factuur — Cashflow" };
}

export default async function InvoiceFormPage({ searchParams }: { searchParams: Promise<Query> }) {
  const { edit, clientId, projectId } = await searchParams;
  const [clients, projects, tradeNames, nextNumber, kor, invoice] = await Promise.all([
    serverApi.cashflow.clients.list(),
    serverApi.cashflow.projects.list(),
    serverApi.cashflow.tradeNames.list(),
    serverApi.cashflow.invoices.nextNumber(),
    serverApi.cashflow.kor.status(),
    edit ? notFoundOn404(serverApi.cashflow.invoices.get(pageId(edit))) : Promise.resolve(null),
  ]);
  return (
    <InvoiceFormClient
      key={dataKey(invoice ?? nextNumber)}
      invoice={invoice}
      clients={clients}
      projects={projects}
      tradeNames={tradeNames}
      nextNumber={nextNumber.invoiceNumber}
      kor={kor}
      startWith={{ clientId: Number(clientId) || undefined, projectId: Number(projectId) || undefined }}
    />
  );
}
