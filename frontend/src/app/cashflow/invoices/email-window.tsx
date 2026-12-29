"use client";

import { invoicePdfFilename } from "@backend/shared/cashflow";
import { Paperclip } from "lucide-react";
import { useRouter } from "next/navigation";
import { useCallback, useMemo, useState } from "react";
import { useDiscardConfirm } from "@/components/ui/form-overlay";
import { api, ApiError, type CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate } from "../cashflow-format";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { Field, TextArea, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { readRecipients } from "../recipients";
import { ActionList } from "../record-window";
import { useSaving } from "../use-saving";
import { emailText } from "./email-text";
import { InvoicePdf } from "./invoice-pdf";
import { invoiceWarnings } from "./invoice-warnings";
import { type FilledElsewhere, MissingList } from "./missing-list";
import { PreviewWindow } from "./preview-window";
import { useWideScreen } from "./use-wide-screen";

interface Mail {
  to: string;
  subject: string;
  message: string;
}

function toBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(",")[1] ?? "");
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(blob);
  });
}

/** Says so when the PDF is what failed: by itself that would look like a bad connection. */
const makePdf = (invoice: CashflowInvoiceFull) =>
  buildInvoicePDFBlob(invoice).catch(() => {
    throw new ApiError("cashflow.pdfFailed", 0);
  });

/** What was mailed before, so nobody sends the same twice without knowing. */
function earlierMail({ mailedAt, remindedAt }: CashflowInvoiceFull): string {
  if (remindedAt && remindedAt > (mailedAt ?? 0)) return t("cashflow.lastReminded", { date: formatDate(remindedAt, "long") });
  return mailedAt ? t("cashflow.lastMailed", { date: formatDate(mailedAt, "long") }) : "";
}

/** Mails an invoice, or a reminder of one that is late. What is missing on it can be filled in without losing the mail. */
export function EmailWindow({ invoice: opened, reminder = false, onClose, onEdit, onFilled, onSent, ...elsewhere }: {
  invoice: CashflowInvoiceFull;
  reminder?: boolean;
  onClose: () => void;
  /** For the invoice form, which is already under this window. */
  onEdit?: () => void;
  /** Gets the invoice after details of the client or the sender were filled in. */
  onFilled?: (invoice: CashflowInvoiceFull) => void;
  /** Gets the invoice as it is now, and what to say about it. */
  onSent: (invoice: CashflowInvoiceFull, message: string) => void;
} & FilledElsewhere) {
  const [invoice, setInvoice] = useState(opened);
  /** Only what was typed: the rest follows from the invoice, also when that is filled in further. */
  const [typed, setTyped] = useState<Partial<Mail>>({});
  const mail: Mail = { to: invoice.clientEmail ?? "", ...emailText(invoice, reminder), ...typed };
  const [errors, setErrors] = useState<Partial<Mail>>({});
  const [made, setMade] = useState<{ of: CashflowInvoiceFull; pdf: Blob } | null>(null);
  const keepPdf = useCallback((pdf: Blob) => setMade({ of: invoice, pdf }), [invoice]);
  const [previewing, setPreviewing] = useState(false);
  const isWide = useWideScreen();
  const { saving, error, run } = useSaving();
  const router = useRouter();
  const { confirmDiscard, dialog } = useDiscardConfirm();
  const warnings = useMemo(() => invoiceWarnings(invoice), [invoice]);
  const earlier = earlierMail(invoice);

  function change(field: keyof Mail, value: string) {
    setTyped((current) => ({ ...current, [field]: value }));
    setErrors((shown) => ({ ...shown, [field]: undefined }));
  }

  function filled(next: CashflowInvoiceFull) {
    setInvoice(next);
    setErrors({});
    onFilled?.(next);
  }

  /** The rest of the invoice is filled in on its form, where this mail is gone. */
  async function editInvoice() {
    if (Object.keys(typed).length > 0 && !(await confirmDiscard())) return;
    if (onEdit) onEdit();
    else router.push(`/cashflow/invoices/new?edit=${invoice.id}`);
  }

  function send() {
    const to = readRecipients(mail.to);
    const wrong = {
      ...(!to && { to: t("Vul een geldig e-mailadres in") }),
      ...(!mail.subject.trim() && { subject: t("cashflow.emailSubjectRequired") }),
      ...(!mail.message.trim() && { message: t("cashflow.emailMessageRequired") }),
    };
    setErrors(wrong);
    if (!to || Object.keys(wrong).length > 0) return;
    void run(async () => {
      const pdf = made?.of === invoice ? made.pdf : await makePdf(invoice);
      const sent = await api.cashflow.invoices.sendEmail(invoice.id, {
        to,
        subject: mail.subject.trim(),
        message: mail.message,
        pdfBase64: await toBase64(pdf),
        reminder,
      });
      onSent(sent.invoice, t(reminder ? "cashflow.toast.reminded" : "cashflow.toast.mailed", { number: invoice.invoiceNumber, to }));
    });
  }

  return (
    <FormWindow
      wide={isWide}
      title={t(reminder ? "cashflow.sendReminder" : "cashflow.mailTitle")}
      subtitle={`${invoice.invoiceNumber} · ${invoice.clientName}`}
      onClose={onClose}
      onSubmit={send}
      submitLabel={t("Versturen")}
      busyLabel={t("cashflow.sending")}
      busy={saving}
      error={error}
    >
      <div className={cn("grid gap-6", isWide && "grid-cols-[minmax(0,26rem)_minmax(0,1fr)]")}>
        <div className="flex min-w-0 flex-col gap-4">
          <MissingList warnings={warnings} invoice={invoice} onEdit={() => void editInvoice()} onFilled={filled} {...elsewhere} />
          {earlier && <p className="text-fin-meta font-medium text-fin-muted">{earlier}</p>}
          <Field label={t("Aan")} error={errors.to}>
            <TextInput
              inputMode="email"
              autoCapitalize="none"
              spellCheck={false}
              autoComplete="email"
              placeholder={t("naam@bedrijf.nl")}
              value={mail.to}
              onChange={(event) => change("to", event.target.value)}
            />
          </Field>
          <Field label={t("Onderwerp")} error={errors.subject}>
            <TextInput value={mail.subject} onChange={(event) => change("subject", event.target.value)} />
          </Field>
          <Field label={t("Bericht")} error={errors.message}>
            <TextArea value={mail.message} onChange={(event) => change("message", event.target.value)} />
          </Field>
          {!isWide && (
            <ActionList
              actions={[
                {
                  icon: Paperclip,
                  label: invoicePdfFilename(invoice.invoiceNumber),
                  detail: t("cashflow.attachment"),
                  onSelect: () => setPreviewing(true),
                },
              ]}
            />
          )}
        </div>
        {isWide && (
          <section aria-label={t("cashflow.attachment")} className="min-w-0">
            <h3 className="mb-1.5 text-fin-meta font-medium text-fin-muted">{t("cashflow.attachment")}</h3>
            <InvoicePdf invoice={invoice} onReady={keepPdf} />
          </section>
        )}
      </div>
      {dialog}
      {previewing && <PreviewWindow invoice={invoice} onClose={() => setPreviewing(false)} />}
    </FormWindow>
  );
}
