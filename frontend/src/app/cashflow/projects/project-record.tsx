"use client";

import { FilePlus, FileText, Trash2 } from "lucide-react";
import { useState } from "react";
import type { CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { Attention } from "../attention";
import { formatEuro } from "../cashflow-format";
import { owedBy } from "../clients/client-summary";
import { EditButton, RecordWindow } from "../record-window";
import { DeleteProjectWindow } from "./delete-project-window";

/** What is known about a project and what can be done with it. */
export function ProjectRecord({ project, onClose, onEdit, onAskRemove, onRemove }: {
  project: CashflowProject;
  onClose: () => void;
  onEdit: () => void;
  /** For a project without invoices. */
  onAskRemove: () => void;
  onRemove: (withInvoices: boolean) => Promise<void>;
}) {
  const [deletes, setDeletes] = useState(false);
  const invoices = `/cashflow/invoices?projectId=${project.id}`;
  const { late, open } = owedBy(project);

  if (deletes) return <DeleteProjectWindow project={project} onClose={() => setDeletes(false)} onDelete={onRemove} />;
  return (
    <RecordWindow
      title={project.name}
      onClose={onClose}
      facts={[
        { label: t("Openstaand"), value: open },
        project.invoiceCount > 0 && { label: t("Betaald"), value: formatEuro(project.totalBilled) },
        { label: t("Klant"), value: project.clientName },
        { label: t("Locatie"), value: project.location },
        { label: t("Omschrijving"), value: project.description && <span className="whitespace-pre-line">{project.description}</span> },
        { label: t("Handelsnaam"), value: project.tradeNameDisplay },
      ]}
      actions={[
        { icon: FilePlus, label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?projectId=${project.id}` },
        project.invoiceCount > 0 && { icon: FileText, label: t("Facturen"), detail: String(project.invoiceCount), href: invoices },
        {
          icon: Trash2,
          label: t("Verwijderen"),
          danger: true,
          onSelect: () => (project.invoiceCount > 0 ? setDeletes(true) : onAskRemove()),
        },
      ]}
      footer={<EditButton onClick={onEdit} />}
    >
      {late && <Attention href={`${invoices}&status=overdue`}>{t("cashflow.amountOverdue", { total: late })}</Attention>}
    </RecordWindow>
  );
}
