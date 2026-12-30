"use client";

import { CalendarClock, Hash, Mail, MapPin, Timer, WalletMinimal } from "lucide-react";
import type { ComponentProps } from "react";
import type { CashflowClient, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { Attention } from "../attention";
import { Facts } from "../facts";
import { invoiceMoment } from "../invoices/invoice-utils";
import { InvoiceRow } from "../invoices/invoice-rows";
import { RowGroup } from "../list-row";
import { ActionList } from "../record-window";
import { ClientStats } from "./client-stats";
import { clientSince, owedBy, rateText, termText } from "./client-summary";

const INVOICES_SHOWN = 3;

export interface ClientDetailsProps {
  client: CashflowClient;
  share: number | null;
  invoices: CashflowInvoiceSummary[];
  /** Left out where they are in a menu. */
  actions?: ComponentProps<typeof ActionList>["actions"];
}

/** The figures of a client, its last invoices, what is known about it and what can be done with it. */
export function ClientDetails({ client, share, invoices, actions }: ClientDetailsProps) {
  const href = `/cashflow/invoices?clientId=${client.id}`;
  const { late } = owedBy(client);
  const latest = invoices
    .filter((invoice) => invoice.clientId === client.id)
    .sort((a, b) => invoiceMoment(b) - invoiceMoment(a))
    .slice(0, INVOICES_SHOWN);
  return (
    <div className="flex flex-col gap-4">
      {late && <Attention href={`${href}&status=overdue`}>{t("cashflow.amountOverdue", { total: late })}</Attention>}
      <ClientStats client={client} share={share} />
      {latest.length > 0 && (
        <RowGroup label={t("cashflow.latestInvoices")}>
          {latest.map((invoice, index) => (
            <InvoiceRow key={invoice.id} invoice={invoice} index={index} hidesClient />
          ))}
        </RowGroup>
      )}
      <Facts
        facts={[
          { icon: Mail, label: t("cashflow.emailShort"), value: client.email || t("cashflow.missing"), danger: !client.email },
          { icon: MapPin, label: t("Adres"), value: client.address || t("cashflow.missing"), danger: !client.address },
          client.standardRate !== null && { icon: WalletMinimal, label: t("cashflow.hourlyRate"), value: rateText(client.standardRate) },
          { icon: Timer, label: t("cashflow.term"), value: termText(client.paymentTermDays) },
          { icon: Hash, label: t("KVK-nummer"), value: client.kvkNumber },
          { icon: CalendarClock, label: t("cashflow.clientSince"), value: clientSince(client) },
        ]}
      />
      {actions && <ActionList actions={actions} />}
    </div>
  );
}
