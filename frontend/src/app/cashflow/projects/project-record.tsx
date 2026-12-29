"use client";

import { AlignLeft, Building2, CircleCheckBig, FilePlus, FileText, Hourglass, MapPin, Trash2, UserRound } from "lucide-react";
import { useState } from "react";
import type { CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { Attention } from "../attention";
import { owedBy } from "../clients/client-summary";
import { ClientAvatar } from "../icon-tile";
import { EditButton, RecordWindow } from "../record-window";
import { Stat, StatPanel } from "../stat-panel";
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
  const { late } = owedBy(project);

  if (deletes) return <DeleteProjectWindow project={project} onClose={() => setDeletes(false)} onDelete={onRemove} />;
  return (
    <RecordWindow
      title={project.name}
      lead={<ClientAvatar id={project.clientId} name={project.clientName} size="lg" className="animate-cf-pop" />}
      onClose={onClose}
      facts={[
        { icon: UserRound, label: t("Klant"), value: project.clientName },
        { icon: MapPin, label: t("Locatie"), value: project.location },
        { icon: AlignLeft, label: t("Omschrijving"), value: project.description && <span className="whitespace-pre-line">{project.description}</span> },
        { icon: Building2, label: t("Handelsnaam"), value: project.tradeNameDisplay },
      ]}
      actions={[
        { icon: FilePlus, hue: "green", label: t("Nieuwe factuur"), href: `/cashflow/invoices/new?projectId=${project.id}` },
        project.invoiceCount > 0 && { icon: FileText, hue: "green", label: t("Facturen"), detail: String(project.invoiceCount), href: invoices },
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
      {project.invoiceCount > 0 && (
        <StatPanel>
          <Stat look={{ icon: CircleCheckBig, hue: "green" }} label={t("Betaald")} amount={project.totalBilled} />
          <Stat look={{ icon: Hourglass, hue: "yellow" }} label={t("Openstaand")} amount={project.totalOpen} />
        </StatPanel>
      )}
    </RecordWindow>
  );
}
