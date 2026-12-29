"use client";

import { FilePlus, FileText, FolderOpen, Mail, ScrollText, Trash2 } from "lucide-react";
import { useState } from "react";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { Attention } from "../attention";
import { formatCount } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import { InUseWindow } from "../in-use-window";
import { EditButton, RecordWindow } from "../record-window";
import { owedBy, rateText, termText } from "./client-summary";

/** What is known about a client and what can be done with it. */
export function ClientRecord({ client, onClose, onEdit, onRemove }: {
  client: CashflowClient;
  onClose: () => void;
  onEdit: () => void;
  /** Only for a client without invoices; with invoices it is told here why that is not possible. */
  onRemove: () => void;
}) {
  /** Takes the place of the record until it is closed, so there is one window at a time. */
  const [shown, setShown] = useState<"contract" | "inUse" | null>(null);
  const invoices = `/cashflow/invoices?clientId=${client.id}`;
  const { late, open } = owedBy(client);

  if (shown === "contract" && client.contractPdfPath) {
    return (
      <DocumentWindow
        title={client.name}
        path={client.contractPdfPath}
        fileName={client.contractPdfName || t("Contract.pdf")}
        onClose={() => setShown(null)}
      />
    );
  }
  if (shown === "inUse") {
    return (
      <InUseWindow
        title={t("cashflow.clientStaysTitle", { name: client.name })}
        text={t("cashflow.clientStaysText", { invoices: formatCount("cashflow.invoiceCount", client.invoiceCount) })}
        invoicesHref={invoices}
        onClose={() => setShown(null)}
      />
    );
  }
  return (
    <RecordWindow
      title={client.name}
      onClose={onClose}
      facts={[
        { label: t("Openstaand"), value: open },
        { label: t("cashflow.emailShort"), value: client.email || t("cashflow.missing"), danger: !client.email },
        { label: t("Adres"), value: client.address || t("cashflow.missing"), danger: !client.address },
        client.standardRate !== null && { label: t("cashflow.hourlyRate"), value: rateText(client.standardRate) },
        { label: t("cashflow.term"), value: termText(client.paymentTermDays) },
        { label: t("KVK-nummer"), value: client.kvkNumber },
      ]}
      actions={[
        { icon: FilePlus, label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?clientId=${client.id}` },
        client.invoiceCount > 0 && { icon: FileText, label: t("Facturen"), detail: String(client.invoiceCount), href: invoices },
        client.projectCount > 0 && {
          icon: FolderOpen,
          label: t("Projecten"),
          detail: String(client.projectCount),
          href: `/cashflow/projects?clientId=${client.id}`,
        },
        client.contractPdfPath && { icon: ScrollText, label: t("Contract bekijken"), onSelect: () => setShown("contract") },
        client.email && {
          icon: Mail,
          label: t("cashflow.writeMail"),
          onSelect: () => window.location.assign(`mailto:${client.email}`),
        },
        {
          icon: Trash2,
          label: t("Verwijderen"),
          danger: true,
          onSelect: () => (client.invoiceCount > 0 ? setShown("inUse") : onRemove()),
        },
      ]}
      footer={<EditButton onClick={onEdit} />}
    >
      {late && <Attention href={`${invoices}&status=overdue`}>{t("cashflow.amountOverdue", { total: late })}</Attention>}
    </RecordWindow>
  );
}
