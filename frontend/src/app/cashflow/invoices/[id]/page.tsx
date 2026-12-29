import type { Metadata } from "next";
import { t } from "@/lib/lang";
import { pageId } from "@/lib/page-id";
import { notFoundOn404, serverApi } from "@/lib/server-api";
import { InvoiceDetailClient } from "./client";

type Props = { params: Promise<{ id: string }> };

const load = async (params: Props["params"]) =>
  notFoundOn404(serverApi.cashflow.invoices.get(pageId((await params).id)));

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { invoiceNumber } = await load(params);
  return { title: `${t("cashflow.emailSubject", { number: invoiceNumber })} — Cashflow` };
}

export default async function InvoiceDetailPage({ params }: Props) {
  return <InvoiceDetailClient initialInvoice={await load(params)} />;
}
