"use client";

import { Eye, Mail, Send, Trash2 } from "lucide-react";
import { type FormEvent, type KeyboardEvent, useEffect, useRef, useState } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import type { CashflowClient, CashflowInvoiceFull, CashflowKorStatus, CashflowProject, CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { cn } from "@/lib/utils";
import { focusFirstInvalid, hasWrongNumber } from "../../form-window";
import { PageHeader } from "../../page-header";
import { RowMenu } from "../../row-menu";
import { PAGE, ROUND_BUTTON, STICKY } from "../../styles";
import { useToast } from "../../toast";
import { useLeaveGuard } from "../../use-leave-guard";
import { EmailWindow } from "../email-window";
import { InvoiceStatusLabel } from "../invoice-status";
import { PreviewWindow } from "../preview-window";
import { useInvoiceActions } from "../use-invoice-actions";
import { ClientSection } from "./client-section";
import { LinesSection } from "./lines-section";
import { SaveBar } from "./save-bar";
import { SettingsSection } from "./settings-section";
import { useInvoiceForm } from "./use-invoice-form";

const LIST = "/cashflow/invoices";

export function InvoiceFormClient({ invoice, clients, projects, tradeNames, nextNumber, kor, startWith }: {
  invoice: CashflowInvoiceFull | null;
  clients: CashflowClient[];
  projects: CashflowProject[];
  tradeNames: CashflowTradeName[];
  nextNumber: string;
  kor: CashflowKorStatus;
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
    kor,
    startWith,
  });
  const { savedInvoice, values, saving } = form;
  const [mailing, setMailing] = useState<CashflowInvoiceFull | null>(null);
  const [preview, setPreview] = useState<CashflowInvoiceFull | null>(null);
  const hasChanges = () => form.dirty || (formElement.current !== null && hasWrongNumber(formElement.current));
  const guard = useLeaveGuard(hasChanges);
  /** What is filled in from a window over the form, so the form does not go on with the old details. */
  const filledInWindow = { onClientSaved: form.clientSaved, onTradeNameSaved: form.tradeNameSaved };
  const { actions, windows } = useInvoiceActions({
    report: actionError.report,
    // Marked as sent from here: its own page shows what comes next. An undo afterwards stays where the user is by then.
    onChange: (after) => after.status !== "draft" && guard.done(`${LIST}/${after.id}`),
    onEdit: () => {},
    onRemoved: () => guard.done(LIST),
    ...filledInWindow,
  });
  const detailHref = savedInvoice && savedInvoice.status !== "draft" ? `${LIST}/${savedInvoice.id}` : null;

  // Counts the saves that were refused. After an answer of the server the message is drawn later than the save ends, so
  // only an effect can be sure that the wrong field, and the section it is in, are there.
  const [refused, setRefused] = useState(0);
  useEffect(() => {
    if (refused > 0 && formElement.current) focusFirstInvalid(formElement.current);
  }, [refused]);

  async function save(toSend = false) {
    if (saving || !formElement.current) return null;
    const saved = hasWrongNumber(formElement.current) ? null : await form.save({ toSend });
    if (!saved) setRefused((count) => count + 1);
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

  /** What was changed is kept: the invoice that is marked is the one on the screen. */
  async function markSent() {
    const saved = hasChanges() ? await save() : savedInvoice;
    if (!saved) return;
    if (saved !== savedInvoice) saySaved(saved);
    actions.markSent(saved);
  }

  function stopMailing(saved: CashflowInvoiceFull) {
    setMailing(null);
    saySaved(saved);
  }

  function showPreview() {
    if (formElement.current && hasWrongNumber(formElement.current)) focusFirstInvalid(formElement.current);
    else setPreview(form.preview);
  }

  /** Enter would save and leave the page while a line is still being typed. In a window over the form it does save. */
  function keepTyping(event: KeyboardEvent<HTMLFormElement>) {
    if (event.key !== "Enter" || !(event.target instanceof HTMLInputElement)) return;
    if (event.currentTarget.contains(event.target)) event.preventDefault();
  }

  return (
    <ActionErrorScope state={actionError} className={cn(PAGE, "min-h-[calc(100dvh-5.125rem)] pb-0 lg:pb-0 xl:min-h-0 xl:pb-16")}>
      {guard.dialog}
      {windows}
      <PageHeader
        back={detailHref ? { href: detailHref, label: t("cashflow.backToInvoice") } : { href: LIST, label: t("Facturen") }}
        title={savedInvoice?.invoiceNumber ?? t("Nieuwe factuur")}
        // Any other status is in its own row further down.
        subtitle={savedInvoice?.status === "overdue" && <InvoiceStatusLabel status="overdue" />}
      >
        <button
          type="button"
          onClick={showPreview}
          aria-label={t("PDF-voorbeeld")}
          title={t("PDF-voorbeeld")}
          className={cn(ROUND_BUTTON, "gap-2 text-sm font-semibold lg:w-auto lg:px-5")}
        >
          <Eye className="size-5" aria-hidden="true" />
          <span className="max-lg:hidden">{t("PDF-voorbeeld")}</span>
        </button>
        {savedInvoice && (
          <RowMenu
            subject={savedInvoice.invoiceNumber}
            items={[
              savedInvoice.status === "draft" &&
                values.status === "draft" && { icon: Send, label: t("cashflow.markSent"), onSelect: () => void markSent() },
              values.status !== "draft" && { icon: Mail, label: t("cashflow.saveAndMail"), onSelect: () => void saveAndMail() },
              { icon: Trash2, label: t("Verwijderen"), danger: true, onSelect: () => actions.remove(savedInvoice) },
            ]}
          />
        )}
      </PageHeader>

      <form
        ref={formElement}
        noValidate
        onSubmit={(event) => void saveAndLeave(event)}
        onKeyDown={keepTyping}
        className="flex flex-1 flex-col gap-6 xl:grid xl:items-start xl:grid-cols-[minmax(0,1fr)_minmax(0,26rem)]"
      >
        <div className="flex min-w-0 flex-col gap-6">
          <ClientSection form={form} />
          <LinesSection form={form} />
        </div>
        {/* No box of its own on a phone: there the bar has to stay at the bottom of the whole form. */}
        <div className={cn("contents xl:flex xl:flex-col xl:gap-4", STICKY)}>
          <SettingsSection form={form} />
          <SaveBar
            total={form.total}
            hasVat={form.vat.length > 0}
            isDraft={values.status === "draft"}
            saving={saving}
            error={form.error}
            onMail={() => void saveAndMail()}
          />
        </div>
      </form>

      {mailing && (
        <EmailWindow
          {...filledInWindow}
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
