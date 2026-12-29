"use client";

import { isReminder } from "@backend/shared/cashflow";
import { useMemo, useState } from "react";
import { api, ApiError, type CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatDate, formatEuro } from "../cashflow-format";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { Field, TextArea, TextInput } from "../field";
import { FormWindow } from "../form-window";
import { readRecipients } from "../recipients";
import { useSaving } from "../use-saving";
import { emailText } from "./email-text";
import { InvoicePdf } from "./invoice-pdf";
import { invoiceWarnings } from "./invoice-warnings";
import { MissingList } from "./missing-list";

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
function earlierMail(invoice: CashflowInvoiceFull): string {
  const { mailedAt, remindedAt } = invoice;
  if (remindedAt && remindedAt > (mailedAt ?? 0)) return t("cashflow.lastReminded", { date: formatDate(remindedAt, "long") });
  return mailedAt ? t("cashflow.lastMailed", { date: formatDate(mailedAt, "long") }) : "";
}

export function EmailWindow({ invoice, onClose, onEdit, onSent }: {
  invoice: CashflowInvoiceFull;
  onClose: () => void;
  /** For the invoice form, which is already under this window. */
  onEdit?: () => void;
  /** Gets the invoice as it is now, and what to say about it. */
  onSent: (invoice: CashflowInvoiceFull, message: string) => void;
}) {
  const [mail, setMail] = useState(() => ({ to: invoice.clientEmail ?? "", ...emailText(invoice) }));
  const [errors, setErrors] = useState<Partial<Record<keyof typeof mail, string>>>({});
  const [pdf, setPdf] = useState<Blob | null>(null);
  const { saving, error, run } = useSaving();
  const warnings = useMemo(() => invoiceWarnings(invoice), [invoice]);
  const reminder = isReminder(invoice);
  const earlier = earlierMail(invoice);

  function change(field: keyof typeof mail, value: string) {
    setMail((typed) => ({ ...typed, [field]: value }));
    setErrors((shown) => ({ ...shown, [field]: undefined }));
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
      const sent = await api.cashflow.invoices.sendEmail(invoice.id, {
        to,
        subject: mail.subject.trim(),
        message: mail.message,
        pdfBase64: await toBase64(pdf ?? (await makePdf(invoice))),
      });
      onSent(sent.invoice, t(reminder ? "cashflow.toast.reminded" : "cashflow.toast.mailed", { number: invoice.invoiceNumber, to }));
    });
  }

  return (
    <FormWindow
      wide
      title={t(reminder ? "cashflow.sendReminder" : "cashflow.mailTitle")}
      subtitle={`${invoice.invoiceNumber} · ${invoice.clientName} · ${formatEuro(invoice.total)}`}
      onClose={onClose}
      onSubmit={send}
      submitLabel={t("Versturen")}
      busyLabel={t("cashflow.sending")}
      busy={saving}
      error={error}
    >
      <div className="grid gap-6 lg:grid-cols-[minmax(0,24rem)_minmax(0,1fr)]">
        <div className="space-y-4">
          <MissingList warnings={warnings} invoice={invoice} onEdit={onEdit} />
          {earlier && <p className="text-sm text-muted-foreground">{earlier}</p>}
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
          <Field label={t("Bericht")} error={errors.message} hint={t("De factuur wordt als PDF-bijlage meegestuurd.")}>
            <TextArea rows={12} value={mail.message} onChange={(event) => change("message", event.target.value)} />
          </Field>
        </div>
        <section aria-label={t("PDF-voorbeeld")} className="min-w-0">
          <h3 className="mb-1.5 text-[0.8125rem] font-medium text-muted-foreground">{t("cashflow.attachment")}</h3>
          <InvoicePdf invoice={invoice} onReady={setPdf} />
        </section>
      </div>
    </FormWindow>
  );
}
