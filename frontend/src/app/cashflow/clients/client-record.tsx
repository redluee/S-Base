"use client";

import { FilePlus, FileText, FolderOpen, Mail, Pencil, ScrollText, Trash2 } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowClient, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount } from "../cashflow-format";
import { DocumentWindow } from "../document-window";
import { InfoWindow } from "../form-window";
import { ClientAvatar } from "../icon-tile";
import { InUseWindow } from "../in-use-window";
import { EditButton, type RecordAction } from "../record-window";
import { RowMenu } from "../row-menu";
import { SECONDARY_BUTTON } from "../styles";
import { ClientDetails } from "./client-details";

/** What is known about a client and what can be done with it: in a window, or next to the list on a desktop. */
export function ClientRecord({ client, share, invoices, onClose, onEdit, onRemove }: {
  client: CashflowClient;
  share: number | null;
  invoices: CashflowInvoiceSummary[];
  /** Without it there is no window: the record stands on the page. */
  onClose?: () => void;
  onEdit: () => void;
  /** Only for a client without invoices; with invoices it is told here why that is not possible. */
  onRemove: () => void;
}) {
  /** Takes the place of the window of the record until it is closed, so there is one window at a time. */
  const [shown, setShown] = useState<"contract" | "inUse" | null>(null);
  const close = () => setShown(null);

  const onTop =
    shown === "contract" && client.contractPdfPath ? (
      <DocumentWindow title={client.name} path={client.contractPdfPath} fileName={client.contractPdfName || t("Contract.pdf")} onClose={close} />
    ) : shown === "inUse" ? (
      <InUseWindow
        title={t("cashflow.clientStaysTitle", { name: client.name })}
        text={t("cashflow.clientStaysText", { invoices: formatCount("cashflow.invoiceCount", client.invoiceCount) })}
        invoicesHref={`/cashflow/invoices?clientId=${client.id}`}
        onClose={close}
      />
    ) : null;
  const newInvoice: RecordAction = { icon: FilePlus, hue: "green", label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?clientId=${client.id}` };
  const actions: (RecordAction | false | "" | null)[] = [
    client.invoiceCount > 0 && {
      icon: FileText,
      hue: "green",
      label: t("cashflow.allInvoices"),
      detail: String(client.invoiceCount),
      href: `/cashflow/invoices?clientId=${client.id}`,
    },
    client.projectCount > 0 && {
      icon: FolderOpen,
      hue: "cyan",
      label: t("Projecten"),
      detail: String(client.projectCount),
      href: `/cashflow/projects?clientId=${client.id}`,
    },
    client.contractPdfPath && { icon: ScrollText, hue: "sand", label: t("Contract bekijken"), onSelect: () => setShown("contract") },
    client.email && { icon: Mail, hue: "violet", label: t("cashflow.writeMail"), onSelect: () => window.location.assign(`mailto:${client.email}`) },
    { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => (client.invoiceCount > 0 ? setShown("inUse") : onRemove()) },
  ];
  const about = { client, share, invoices };
  const avatar = <ClientAvatar id={client.id} name={client.name} size="lg" className="animate-cf-pop" />;

  if (!onClose) {
    return (
      <>
        <div className="flex flex-col gap-4">
          <div className="flex flex-wrap items-center gap-x-3 gap-y-2 px-1">
            {avatar}
            <h2 className="min-w-40 flex-1 font-fin-display text-fin-amount text-fin-strong wrap-anywhere">{client.name}</h2>
            <div className="flex shrink-0 items-center gap-2">
              <ButtonLink href={newInvoice.href ?? ""} variant="outline" className={SECONDARY_BUTTON}>
                <FilePlus aria-hidden="true" />
                {newInvoice.label}
              </ButtonLink>
              <Button variant="outline" onClick={onEdit} className={SECONDARY_BUTTON}>
                <Pencil aria-hidden="true" />
                {t("Bewerken")}
              </Button>
              <RowMenu subject={client.name} items={actions} />
            </div>
          </div>
          <ClientDetails {...about} />
        </div>
        {onTop}
      </>
    );
  }
  return (
    onTop ?? (
      <InfoWindow title={client.name} lead={avatar} onClose={onClose} footer={<EditButton onClick={onEdit} />}>
        <ClientDetails {...about} actions={[newInvoice, ...actions]} />
      </InfoWindow>
    )
  );
}
