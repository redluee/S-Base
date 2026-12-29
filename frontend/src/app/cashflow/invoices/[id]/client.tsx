"use client";

import { hasNewerVersion, isOpenInvoice, isReminder, sumAmounts, vatGroups } from "@backend/shared/cashflow";
import { Bell, CalendarDays, Check, Download, Mail, Pencil, Send, Trash2, Undo2 } from "lucide-react";
import { useRouter } from "next/navigation";
import type { ComponentType } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowInvoiceFull } from "@/lib/api";
import { keepPlace } from "@/lib/keep-place";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { cn } from "@/lib/utils";
import { formatDate, formatEuro } from "../../cashflow-format";
import { PageHeader } from "../../page-header";
import { RowMenu } from "../../row-menu";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../../styles";
import type { AttentionRow } from "../attention-rows";
import { invoiceWarnings } from "../invoice-warnings";
import { MissingList } from "../missing-list";
import { isTermPassed } from "../new/form-summaries";
import { type InvoiceActions, useInvoiceActions } from "../use-invoice-actions";
import { VatLines } from "../vat-lines";
import { InvoiceFacts } from "./invoice-facts";
import { InvoiceLines } from "./invoice-lines";
import { aboutInvoice, statusLine } from "./invoice-view";

interface NextStep {
  icon: ComponentType;
  label: string;
  onSelect: () => void;
}

/** What is usually done next with this invoice, the first of these before the others. */
function nextSteps(invoice: CashflowInvoiceFull, actions: InvoiceActions): NextStep[] {
  if (invoice.status === "draft") return [{ icon: Mail, label: t("Versturen"), onSelect: () => actions.mail(invoice) }];
  if (!isOpenInvoice(invoice.status)) return [];
  const paid = { icon: Check, label: t("Markeer als betaald"), onSelect: () => actions.askPaid(invoice) };
  if (!isReminder(invoice)) return [paid];
  return [{ icon: Bell, label: t("cashflow.sendReminder"), onSelect: () => actions.remind(invoice) }, paid];
}

/** What is not missing on the invoice but still wrong with it. */
function alerts(invoice: CashflowInvoiceFull, actions: InvoiceActions, editHref: string): AttentionRow[] {
  const rows: AttentionRow[] = [];
  if (hasNewerVersion(invoice)) {
    rows.push({
      key: "changed",
      texts: [t("cashflow.changedAfterMail")],
      action: t("cashflow.sendAgain"),
      onOpen: () => actions.mail(invoice),
    });
  }
  if (invoice.status === "draft" && isTermPassed(invoice.status, invoice.paymentDueDate)) {
    rows.push({ key: "term", texts: [t("cashflow.termPassed")], action: t("Bewerken"), href: editHref });
  }
  return rows;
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
  const { status, remindedAt } = invoice;
  const isDraft = status === "draft";
  const isPaid = status === "paid";
  const overdue = status === "overdue";
  const steps = nextSteps(invoice, actions);
  const editHref = `/cashflow/invoices/new?edit=${invoice.id}`;
  const wasMailed = invoice.mailedAt !== null || remindedAt !== null;

  function filled(next: CashflowInvoiceFull) {
    setInvoice(next);
    keepPlace();
    router.refresh();
  }

  return (
    <ActionErrorScope state={actionError} className={PAGE}>
      {windows}
      <PageHeader
        back={{ href: "/cashflow/invoices", label: t("Facturen") }}
        title={invoice.invoiceNumber}
        subtitle={aboutInvoice(invoice)}
      >
        <RowMenu
          subject={invoice.invoiceNumber}
          items={[
            !isDraft && { icon: Pencil, label: t("Bewerken"), href: editHref },
            { icon: Download, label: t("PDF downloaden"), onSelect: () => actions.download(invoice) },
            isDraft && { icon: Send, label: t("cashflow.markSent"), onSelect: () => actions.markSent(invoice) },
            !isDraft && {
              icon: Mail,
              label: t(wasMailed ? "cashflow.sendInvoiceAgain" : "cashflow.mailTitle"),
              onSelect: () => actions.mail(invoice),
            },
            isPaid && { icon: CalendarDays, label: t("Betaaldatum wijzigen"), onSelect: () => actions.askPaid(invoice) },
            isPaid && { icon: Undo2, label: t("cashflow.markUnpaid"), onSelect: () => actions.markUnpaid(invoice) },
            { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => actions.remove(invoice) },
          ]}
        />
      </PageHeader>

      <div className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <p className="fin-num text-fin-figure text-fin-strong wrap-anywhere">{formatEuro(invoice.total)}</p>
          <p className={cn("text-sm font-medium text-balance", overdue ? "text-fin-danger" : "text-fin-muted")}>{statusLine(invoice)}</p>
          {overdue && remindedAt && (
            <p className="text-sm font-medium text-balance text-fin-muted">{t("cashflow.lastReminded", { date: formatDate(remindedAt, "long") })}</p>
          )}
        </div>
        {steps.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {steps.map(({ icon: Icon, label, onSelect }, index) => (
              <Button
                key={label}
                variant={index === 0 ? "default" : "outline"}
                onClick={onSelect}
                className={cn(
                  index === 0 ? PRIMARY_BUTTON : SECONDARY_BUTTON,
                  "max-sm:flex-1",
                  // Without their icons two of these fit next to each other on a phone.
                  steps.length > 1 && "max-sm:px-3 max-sm:[&_svg]:hidden",
                )}
              >
                <Icon aria-hidden="true" />
                {label}
              </Button>
            ))}
            {isDraft && (
              <ButtonLink href={editHref} variant="outline" className={cn(SECONDARY_BUTTON, "max-sm:flex-1")}>
                <Pencil aria-hidden="true" />
                {t("Bewerken")}
              </ButtonLink>
            )}
          </div>
        )}
      </div>

      <MissingList warnings={invoiceWarnings(invoice)} invoice={invoice} before={alerts(invoice, actions, editHref)} onFilled={filled} />
      <div className="flex flex-col gap-3 empty:hidden">
        <InvoiceLines invoice={invoice} />
        <VatLines groups={vatGroups(invoice.lines)} net={sumAmounts([invoice.total, -invoice.vatTotal])} />
      </div>
      <InvoiceFacts invoice={invoice} />
    </ActionErrorScope>
  );
}
