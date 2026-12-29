"use client";

import { Eye, Mail, Trash2 } from "lucide-react";
import { type FormEvent, type KeyboardEvent, useRef, useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import type { CashflowClient, CashflowInvoiceFull, CashflowProject, CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { formatDate, formatEuro } from "../../cashflow-format";
import { focusFirstInvalid, hasWrongNumber } from "../../form-window";
import { PageHeader } from "../../page-header";
import { RowMenu } from "../../row-menu";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "../../styles";
import { useToast } from "../../toast";
import { useLeaveGuard } from "../../use-leave-guard";
import { EmailWindow } from "../email-window";
import { PreviewWindow } from "../invoice-pdf";
import { InvoiceStatusLabel } from "../invoice-status";
import { useInvoiceActions } from "../use-invoice-actions";
import { DetailsSection } from "./details-section";
import { LinesSection } from "./lines-section";
import { PartySection } from "./party-section";
import { useInvoiceForm } from "./use-invoice-form";

const LIST = "/cashflow/invoices";

export function InvoiceFormClient({ invoice, clients, projects, tradeNames, nextNumber, startWith }: {
  invoice: CashflowInvoiceFull | null;
  clients: CashflowClient[];
  projects: CashflowProject[];
  tradeNames: CashflowTradeName[];
  nextNumber: string;
  startWith: { clientId?: number; projectId?: number };
}) {
  const formElement = useRef<HTMLFormElement>(null);
  const actionError = useActionError();
  const toast = useToast();
  const form = useInvoiceForm({
    invoice,
    clients,
    projects,
    tradeNames,
    nextNumber,
    startWith,
  });
  const { savedInvoice, values, saving } = form;
  const [mailing, setMailing] = useState<CashflowInvoiceFull | null>(null);
  const [preview, setPreview] = useState<CashflowInvoiceFull | null>(null);
  const guard = useLeaveGuard(() => form.dirty || (formElement.current !== null && hasWrongNumber(formElement.current)));
  const { actions, windows } = useInvoiceActions({
    report: actionError.report,
    onChange: () => {},
    onRemoved: () => guard.done(LIST),
  });
  const detailHref = savedInvoice && savedInvoice.status !== "draft" ? `${LIST}/${savedInvoice.id}` : null;

  async function save(toSend = false) {
    if (saving || !formElement.current) return null;
    const saved = hasWrongNumber(formElement.current) ? null : await form.save({ toSend });
    if (!saved) focusFirstInvalid(formElement.current);
    return saved;
  }

  const saySaved = ({ status, invoiceNumber }: CashflowInvoiceFull) =>
    toast(t(status === "draft" ? "cashflow.toast.draftSaved" : "cashflow.toast.invoiceSaved", { number: invoiceNumber }));

  async function saveAndLeave(event: FormEvent) {
    event.preventDefault();
    const saved = await save();
    if (!saved) return;
    saySaved(saved);
    guard.done(saved.status === "draft" ? LIST : `${LIST}/${saved.id}`);
  }

  async function saveAndMail() {
    const saved = await save(true);
    if (!saved) return;
    guard.moveTo(`${LIST}/new?edit=${saved.id}`);
    setMailing(saved);
  }

  function stopMailing(saved: CashflowInvoiceFull) {
    setMailing(null);
    saySaved(saved);
  }

  function showPreview() {
    if (formElement.current && hasWrongNumber(formElement.current)) focusFirstInvalid(formElement.current);
    else setPreview(form.preview());
  }

  /** Enter would save and leave the page while a line is still being typed. In a window over the form it does save. */
  function keepTyping(event: KeyboardEvent<HTMLFormElement>) {
    if (event.key !== "Enter" || !(event.target instanceof HTMLInputElement)) return;
    if (event.currentTarget.contains(event.target)) event.preventDefault();
  }

  const isDraft = values.status === "draft";
  const mailButton = (
    <Button
      type="button"
      variant={isDraft ? "default" : "outline"}
      disabled={saving}
      onClick={() => void saveAndMail()}
      className={`${isDraft ? PRIMARY_BUTTON : SECONDARY_BUTTON} flex-1 max-[22rem]:px-2 max-[22rem]:[&>svg]:hidden sm:flex-none`}
    >
      <Mail aria-hidden="true" />
      {t(isDraft ? "Versturen" : "cashflow.saveAndMail")}
    </Button>
  );
  const saveButton = (
    <Button
      type="submit"
      variant={isDraft ? "outline" : "default"}
      disabled={saving}
      className={`${isDraft ? SECONDARY_BUTTON : PRIMARY_BUTTON} flex-1 max-[22rem]:px-2 max-[22rem]:[&>svg]:hidden sm:flex-none`}
    >
      {saving ? t("Bezig met opslaan...") : t(isDraft ? "Opslaan als concept" : "Opslaan")}
    </Button>
  );

  return (
    <ActionErrorScope state={actionError} className={PAGE}>
      {guard.dialog}
      {windows}
      <PageHeader
        back={detailHref ? { href: detailHref, label: t("cashflow.backToInvoice") } : { href: LIST, label: t("Facturen") }}
        title={savedInvoice ? t("cashflow.editInvoiceTitle", { number: savedInvoice.invoiceNumber }) : t("Nieuwe factuur")}
        badge={savedInvoice && <InvoiceStatusLabel status={savedInvoice.status} className="text-sm" />}
        subtitle={
          savedInvoice?.mailedAt && t("cashflow.alreadyMailed", { date: formatDate(savedInvoice.mailedAt, "long") })
        }
      >
        <Button type="button" variant="outline" onClick={showPreview} className={SECONDARY_BUTTON}>
          <Eye aria-hidden="true" />
          {t("PDF-voorbeeld")}
        </Button>
        {savedInvoice && (
          <RowMenu
            subject={savedInvoice.invoiceNumber}
            items={[{ icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => actions.remove(savedInvoice) }]}
          />
        )}
      </PageHeader>

      <form ref={formElement} noValidate onSubmit={(event) => void saveAndLeave(event)} onKeyDown={keepTyping} className="space-y-6">
        <PartySection form={form} />
        <LinesSection form={form} />
        <DetailsSection form={form} />
        <div className="sticky bottom-0 z-20 -mx-4 space-y-3 border-t border-border bg-background px-4 pt-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:-mx-6 sm:px-6">
          <InlineAlert>{form.error}</InlineAlert>
          <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2">
            <p className="flex items-baseline gap-2 max-sm:w-full max-sm:justify-between" aria-live="polite">
              <span className="text-sm text-muted-foreground">{t("Factuurtotaal")}</span>
              <span className="text-xl font-semibold text-foreground tabular-nums">{formatEuro(form.total)}</span>
            </p>
            <div className="flex gap-2 max-sm:w-full">
              {!isDraft && mailButton}
              {saveButton}
              {isDraft && mailButton}
            </div>
          </div>
        </div>
      </form>

      {mailing && (
        <EmailWindow
          invoice={mailing}
          onClose={() => stopMailing(mailing)}
          onEdit={() => stopMailing(mailing)}
          onSent={(sent, message) => {
            setMailing(null);
            toast(message);
            guard.done(`${LIST}/${sent.id}`);
          }}
        />
      )}
      {preview && <PreviewWindow invoice={preview} onClose={() => setPreview(null)} />}
    </ActionErrorScope>
  );
}
