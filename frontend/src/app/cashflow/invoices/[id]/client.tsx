"use client";

import { isOpenInvoice } from "@backend/shared/cashflow";
import { Bell, CalendarDays, Check, Download, Mail, Pencil, Send, Trash2, Undo2 } from "lucide-react";
import { useRouter } from "next/navigation";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { cn } from "@/lib/utils";
import { formatDate, formatEuro } from "../../cashflow-format";
import { PageHeader } from "../../page-header";
import { RowMenu } from "../../row-menu";
import { CARD, PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON, SECTION_TITLE } from "../../styles";
import { InvoiceStatusLabel } from "../invoice-status";
import { describeLine, mailLabel, statusDetail } from "../invoice-utils";
import { useInvoiceActions } from "../use-invoice-actions";
import { InvoiceFacts } from "./invoice-facts";

function dueText(invoice: CashflowInvoiceFull): string {
  if (invoice.status === "paid") {
    return invoice.datePaid ? t("cashflow.paidOn", { date: formatDate(invoice.datePaid, "long") }) : t("Betaald");
  }
  if (!invoice.paymentDueDate) return "";
  const due = t("cashflow.dueBefore", { date: formatDate(invoice.paymentDueDate, "long") });
  const detail = statusDetail(invoice);
  if (!detail) return due;
  return `${due} · ${invoice.status === "overdue" ? t("cashflow.lateBy", { days: detail }) : detail}`;
}

function InvoiceLines({ invoice }: { invoice: CashflowInvoiceFull }) {
  return (
    <section aria-labelledby="invoice-lines" className={CARD}>
      <h2 id="invoice-lines" className={cn(SECTION_TITLE, "px-4 pt-4 pb-2")}>
        {t("Factuurregels")}
      </h2>
      {invoice.lines.length === 0 ? (
        <p className="px-4 pb-4 text-sm text-muted-foreground">{t("Geen regels toegevoegd.")}</p>
      ) : (
        <ul className="divide-y divide-border">
          {invoice.lines.map((line) => (
            <li key={line.id} className="flex items-start justify-between gap-4 px-4 py-3 text-sm">
              <div className="min-w-0">
                <p className="font-medium text-foreground wrap-anywhere">{line.taskDescription || "—"}</p>
                <p className="text-muted-foreground tabular-nums">
                  {[line.date && formatDate(line.date), describeLine(line)].filter(Boolean).join(" · ")}
                </p>
              </div>
              <p className="font-medium whitespace-nowrap text-foreground tabular-nums">{formatEuro(line.totalCost)}</p>
            </li>
          ))}
        </ul>
      )}
      <div className="flex items-baseline justify-between gap-4 border-t border-border px-4 py-3">
        <p className="text-sm font-medium text-muted-foreground">{t("Factuurtotaal")}</p>
        <p className="text-base font-semibold text-foreground tabular-nums">{formatEuro(invoice.total)}</p>
      </div>
      {invoice.isKor && <p className="px-4 pb-4 text-[0.8125rem] text-muted-foreground">{t("cashflow.korApplies")}</p>}
    </section>
  );
}

export function InvoiceDetailClient({ initialInvoice }: { initialInvoice: CashflowInvoiceFull }) {
  const actionError = useActionError();
  const router = useRouter();
  const [invoice, setInvoice] = useServerState(initialInvoice);
  const { actions, windows } = useInvoiceActions({
    report: actionError.report,
    onChange: setInvoice,
    onRemoved: () => router.push("/cashflow/invoices"),
  });
  const { status } = invoice;
  const overdue = status === "overdue";
  const MailIcon = overdue ? Bell : Mail;
  const editHref = `/cashflow/invoices/new?edit=${invoice.id}`;

  return (
    <ActionErrorScope state={actionError} className={PAGE}>
      {windows}
      <PageHeader
        back={{ href: "/cashflow/invoices", label: t("Facturen") }}
        title={t("cashflow.invoiceTitle", { number: invoice.invoiceNumber })}
        badge={<InvoiceStatusLabel status={status} className="text-sm" />}
        subtitle={[invoice.clientName, invoice.projectName || invoice.name].filter(Boolean).join(" · ")}
      >
        {isOpenInvoice(status) && (
          <Button onClick={() => actions.askPaid(invoice)} className={PRIMARY_BUTTON}>
            <Check aria-hidden="true" />
            {t("Markeer als betaald")}
          </Button>
        )}
        {status !== "paid" && (
          <Button
            variant={status === "draft" ? "default" : "outline"}
            onClick={() => actions.mail(invoice)}
            className={status === "draft" ? PRIMARY_BUTTON : SECONDARY_BUTTON}
          >
            <MailIcon aria-hidden="true" />
            {mailLabel(invoice)}
          </Button>
        )}
        <Button
          variant="outline"
          onClick={() => actions.download(invoice)}
          className={cn(SECONDARY_BUTTON, status !== "paid" && "max-sm:hidden")}
        >
          <Download aria-hidden="true" />
          {t("PDF downloaden")}
        </Button>
        <ButtonLink href={editHref} variant="outline" className={cn(SECONDARY_BUTTON, "max-lg:hidden")}>
          <Pencil aria-hidden="true" />
          {t("Bewerken")}
        </ButtonLink>
        <RowMenu
          subject={invoice.invoiceNumber}
          items={[
            { icon: Pencil, label: t("Bewerken"), href: editHref },
            { icon: Download, label: t("PDF downloaden"), onSelect: () => actions.download(invoice) },
            status === "draft" && { icon: Send, label: t("cashflow.markSent"), onSelect: () => actions.markSent(invoice) },
            status === "paid" && { icon: Mail, label: mailLabel(invoice), onSelect: () => actions.mail(invoice) },
            status === "paid" && { icon: CalendarDays, label: t("Betaaldatum wijzigen"), onSelect: () => actions.askPaid(invoice) },
            status === "paid" && { icon: Undo2, label: t("cashflow.markUnpaid"), onSelect: () => actions.markUnpaid(invoice) },
            { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => actions.remove(invoice) },
          ]}
        />
      </PageHeader>

      <div>
        <p className="text-4xl font-semibold text-foreground">{formatEuro(invoice.total)}</p>
        <p className={cn("mt-1 text-sm", overdue ? "text-destructive" : "text-muted-foreground")}>{dueText(invoice)}</p>
        {overdue && invoice.remindedAt && (
          <p className="mt-1 text-sm text-muted-foreground">
            {t("cashflow.lastReminded", { date: formatDate(invoice.remindedAt, "long") })}
          </p>
        )}
      </div>

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <InvoiceLines invoice={invoice} />
        <InvoiceFacts invoice={invoice} />
      </div>
    </ActionErrorScope>
  );
}
