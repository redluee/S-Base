"use client";

import { textToHtml } from "@backend/shared/mail-html";
import { ChevronRight } from "lucide-react";
import { type MouseEvent, useEffect, useMemo, useState } from "react";
import { api, type CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatEuro } from "../cashflow-format";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { Field, TextArea, TextInput } from "../field";
import { FormWindow, focusFirstInvalid } from "../form-window";
import { PdfView } from "../pdf-view";
import { useSaving } from "../use-saving";
import { emailText, readRecipients } from "./email-text";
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

function openLinkInNewTab(event: MouseEvent) {
  const link = event.target instanceof Element ? event.target.closest("a") : null;
  if (!link) return;
  event.preventDefault();
  window.open(link.href, "_blank", "noopener,noreferrer");
}

export function EmailWindow({ invoice, onClose, onSent }: {
  invoice: CashflowInvoiceFull;
  onClose: () => void;
  onSent: (invoice: CashflowInvoiceFull, to: string) => void;
}) {
  const [mail, setMail] = useState(() => ({ to: invoice.clientEmail ?? "", ...emailText(invoice) }));
  const [errors, setErrors] = useState<Partial<Record<keyof typeof mail, string>>>({});
  const [pdf, setPdf] = useState<Blob | null>(null);
  const [pdfFailed, setPdfFailed] = useState(false);
  const { saving, error, run } = useSaving();
  const html = useMemo(() => textToHtml(mail.message), [mail.message]);
  const warnings = useMemo(() => invoiceWarnings(invoice), [invoice]);

  useEffect(() => {
    let current = true;
    buildInvoicePDFBlob(invoice).then(
      (blob) => current && setPdf(blob),
      () => current && setPdfFailed(true),
    );
    return () => {
      current = false;
    };
  }, [invoice]);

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
    if (!to || Object.keys(wrong).length > 0) return focusFirstInvalid();
    void run(async () => {
      const pdfBase64 = await toBase64(pdf ?? (await buildInvoicePDFBlob(invoice)));
      const sent = await api.cashflow.invoices.sendEmail(invoice.id, {
        to,
        subject: mail.subject.trim(),
        message: mail.message,
        pdfBase64,
      });
      onSent(sent.invoice, to);
    });
  }

  return (
    <FormWindow
      wide
      title={t(invoice.status === "overdue" ? "cashflow.reminderTitle" : "Factuur e-mailen")}
      subtitle={`${invoice.invoiceNumber} · ${invoice.clientName} · ${formatEuro(invoice.total)}`}
      onClose={onClose}
      onSubmit={send}
      submitLabel={t("Verzenden")}
      busyLabel={t("Verzenden...")}
      busy={saving}
      error={error}
    >
      <div className="grid gap-6 lg:grid-cols-[minmax(0,24rem)_minmax(0,1fr)]">
        <div className="space-y-4">
          <MissingList warnings={warnings} />
          <Field label={t("Aan")} error={errors.to}>
            <TextInput
              type="email"
              multiple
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
            <TextArea rows={10} value={mail.message} onChange={(event) => change("message", event.target.value)} />
          </Field>
          <details className="group">
            <summary className="flex min-h-11 cursor-pointer list-none items-center gap-1.5 rounded-lg text-sm font-medium text-muted-foreground outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-brand [&::-webkit-details-marker]:hidden">
              <ChevronRight className="size-4 transition-transform group-open:rotate-90" aria-hidden="true" />
              {t("Voorbeeld van bericht")}
            </summary>
            <div
              className="rounded-lg bg-secondary/40 px-3 py-2 text-sm wrap-anywhere [&_a]:underline"
              onClick={openLinkInNewTab}
              // textToHtml escapes the text and only adds links and line breaks.
              dangerouslySetInnerHTML={{ __html: html }}
            />
          </details>
        </div>
        <section aria-label={t("PDF-voorbeeld")} className="min-w-0">
          <h3 className="mb-1.5 text-[0.8125rem] font-medium text-muted-foreground">{t("cashflow.attachment")}</h3>
          {pdfFailed ? (
            <p className="py-16 text-center text-sm text-destructive">{t("PDF-voorbeeld kon niet worden geladen")}</p>
          ) : (
            <PdfView source={pdf} label={t("cashflow.pdfOf", { number: invoice.invoiceNumber })} />
          )}
        </section>
      </div>
    </FormWindow>
  );
}
