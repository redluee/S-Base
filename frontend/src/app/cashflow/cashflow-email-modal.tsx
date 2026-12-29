"use client";

import { useState, useCallback, useEffect, useMemo, useRef } from "react";
import { Mail, X, Send, Loader2 } from "lucide-react";
import { t } from "@/lib/lang";
import { api, apiErrorMessage } from "@/lib/api";
import type { CashflowInvoiceFull } from "@/lib/api";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { buildInvoicePDFBlob } from "./cashflow-pdf";
import { formatEuro, formatDate } from "./cashflow-format";
import { textToHtml } from "@backend/shared/mail-html";
import { Field } from "@/app/cashflow/field";


function blobToBase64(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onloadend = () => {
      const result = reader.result as string;
      resolve(result.split(",")[1] ?? "");
    };
    reader.onerror = reject;
    reader.readAsDataURL(blob);
  });
}

function buildDefaultMessage(invoice: CashflowInvoiceFull): string {
  const subject = invoice.projectName || invoice.name;
  const parts = [
    t("cashflow.emailIntro", {
      client: invoice.clientName,
      number: invoice.invoiceNumber,
      forSubject: subject ? t("cashflow.emailForSubject", { subject }) : "",
      total: formatEuro(invoice.total),
    }),
  ];
  if (invoice.paymentDueDate) parts.push(t("cashflow.emailDueDate", { date: formatDate(invoice.paymentDueDate, "long") }));
  parts.push(t("cashflow.emailClosing", { sender: invoice.tradeNameDisplay ?? "" }));
  return parts.join("");
}

function openPreviewLinkInNewTab(event: React.MouseEvent) {
  const link = (event.target as HTMLElement).closest("a");
  if (!link) return;
  event.preventDefault();
  window.open(link.href, "_blank", "noopener,noreferrer");
}

interface CashflowEmailInvoiceModalProps {
  invoice: CashflowInvoiceFull;
  onClose: () => void;
  onSent?: (invoice: CashflowInvoiceFull) => void;
}

export function CashflowEmailInvoiceModal({ invoice, onClose, onSent }: CashflowEmailInvoiceModalProps) {
  const [to, setTo] = useState(invoice.clientEmail || "");
  const [subject, setSubject] = useState(t("cashflow.emailSubject", { number: invoice.invoiceNumber }));
  const [message, setMessage] = useState(() => buildDefaultMessage(invoice));
  const messageHtml = useMemo(() => textToHtml(message), [message]);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [previewError, setPreviewError] = useState("");
  const pdfBlobRef = useRef<Blob | null>(null);

  useEffect(() => {
    let cancelled = false;
    let objectUrl: string | null = null;
    (async () => {
      try {
        const blob = await buildInvoicePDFBlob(invoice);
        if (cancelled) return;
        pdfBlobRef.current = blob;
        objectUrl = URL.createObjectURL(blob);
        setPreviewUrl(objectUrl);
      } catch {
        if (!cancelled) setPreviewError(t("PDF-voorbeeld kon niet worden geladen"));
      }
    })();
    return () => {
      cancelled = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [invoice]);

  const handleSend = useCallback(async () => {
    setError("");
    if (!to.trim()) {
      setError(t("Vul een geldig e-mailadres in"));
      return;
    }
    setSending(true);
    try {
      const blob = pdfBlobRef.current ?? (await buildInvoicePDFBlob(invoice));
      const pdfBase64 = await blobToBase64(blob);
      const result = await api.cashflow.invoices.sendEmail(invoice.id, {
        to: to.trim(),
        subject: subject.trim(),
        message,
        pdfBase64,
      });
      onSent?.(result.invoice);
      onClose();
    } catch (e: unknown) {
      setError(apiErrorMessage(e, "Fout bij verzenden e-mail"));
    } finally {
      setSending(false);
    }
  }, [to, subject, message, invoice, onClose, onSent]);

  return (
    <ModalOverlay open onClose={onClose} label={t("Factuur e-mailen")} backdropClassName="bg-black/70">
      <div className="bg-zinc-900 border border-zinc-800 rounded-xl w-[92vw] max-w-5xl h-[88dvh] shadow-xl flex flex-col overflow-hidden">
        <div className="flex items-center justify-between gap-3 px-5 py-4 border-b border-zinc-800 shrink-0">
          <div className="flex items-center gap-2">
            <Mail className="size-4 text-brand" />
            <h3 className="text-base font-bold text-white">{t("Factuur e-mailen")}</h3>
          </div>
          <button
            onClick={onClose}
            className="-m-2 flex size-11 items-center justify-center text-zinc-400 hover:text-zinc-200 transition-colors cursor-pointer"
            aria-label={t("Sluiten")}
          >
            <X className="size-4" />
          </button>
        </div>

        <div className="flex min-h-0 flex-1 flex-col overflow-y-auto lg:flex-row lg:overflow-hidden">
          <div className="lg:w-[380px] shrink-0 p-5 space-y-4 border-b lg:overflow-y-auto lg:border-b-0 lg:border-r border-zinc-800">
            <Field label={t("Aan")}>
              <input
                type="email"
                value={to}
                onChange={(e) => setTo(e.target.value)}
                className="min-h-11 w-full text-sm bg-zinc-950 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-brand"
                placeholder={t("naam@bedrijf.nl")}
              />
            </Field>

            <Field label={t("Onderwerp")}>
              <input
                type="text"
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                className="min-h-11 w-full text-sm bg-zinc-950 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-brand"
              />
            </Field>

            <Field label={t("Bericht")}>
              <textarea
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                rows={8}
                className="w-full text-sm bg-zinc-950 border border-zinc-700 rounded-lg px-3 py-2 text-white focus:outline-none focus:border-brand resize-none"
              />
            </Field>

            <div className="space-y-1.5">
              <p className="text-xs font-medium text-zinc-400">{t("Voorbeeld van bericht")}</p>
              <div
                className="w-full text-sm bg-zinc-950/60 border border-zinc-800 rounded-lg px-3 py-2 text-zinc-300 break-words [&_a]:text-brand [&_a]:underline"
                onClick={openPreviewLinkInNewTab}
                dangerouslySetInnerHTML={{ __html: messageHtml }}
              />
            </div>

            <p className="text-xs text-zinc-500">
              {t("De factuur wordt als PDF-bijlage meegestuurd.")}
            </p>
          </div>

          <div className="h-[60vh] shrink-0 bg-zinc-950/40 p-3 sm:p-4 lg:h-auto lg:min-h-0 lg:flex-1 lg:shrink">
            {previewUrl ? (
              <iframe title={t("PDF-voorbeeld")} src={previewUrl} className="w-full h-full rounded-lg bg-white border border-zinc-800" />
            ) : previewError ? (
              <div className="flex items-center justify-center h-full text-xs text-rose-400">{previewError}</div>
            ) : (
              <div className="flex items-center justify-center h-full text-zinc-500">
                <Loader2 className="size-5 animate-spin" />
              </div>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-end gap-2 px-5 py-4 border-t border-zinc-800 shrink-0">
          {error && <p role="alert" className="w-full text-xs text-rose-400 sm:mr-auto sm:w-auto">{error}</p>}
          <button
            onClick={onClose}
            className="min-h-11 px-3 py-1.5 text-xs font-medium text-zinc-400 hover:text-zinc-200 bg-zinc-800 hover:bg-zinc-700 rounded-lg transition-colors cursor-pointer"
          >
            {t("Annuleren")}
          </button>
          <button
            onClick={handleSend}
            disabled={sending}
            className="flex min-h-11 items-center gap-1.5 px-3 py-1.5 text-xs font-semibold text-black bg-brand hover:bg-brand/90 rounded-lg transition-colors cursor-pointer disabled:opacity-60"
          >
            {sending ? <Loader2 className="size-3.5 animate-spin" /> : <Send className="size-3.5" />}
            {sending ? t("Verzenden...") : t("Verzenden")}
          </button>
        </div>
      </div>
    </ModalOverlay>
  );
}

interface CashflowEmailInvoiceButtonProps {
  invoice?: CashflowInvoiceFull;
  invoiceId?: number;
  iconOnly?: boolean;
  onSent?: (invoice: CashflowInvoiceFull) => void;
}

export function CashflowEmailInvoiceButton({ invoice: initialInvoice, invoiceId, iconOnly, onSent }: CashflowEmailInvoiceButtonProps) {
  const [open, setOpen] = useState(false);
  const [loading, setLoading] = useState(false);
  const [invoice, setInvoice] = useState<CashflowInvoiceFull | null>(initialInvoice ?? null);
  const [error, setError] = useState("");

  const handleClick = useCallback(async (e?: React.MouseEvent) => {
    if (e) e.stopPropagation();
    if (initialInvoice) {
      setInvoice(initialInvoice);
      setOpen(true);
      return;
    }
    if (!invoiceId) return;
    setLoading(true);
    setError("");
    try {
      const inv = await api.cashflow.invoices.get(invoiceId);
      setInvoice(inv);
      setOpen(true);
    } catch (err) {
      setError(apiErrorMessage(err, "Fout bij ophalen factuur"));
    } finally {
      setLoading(false);
    }
  }, [initialInvoice, invoiceId]);

  const buttonClass = iconOnly
    ? "p-1.5 rounded-lg text-zinc-400 hover:text-brand hover:bg-brand/10 transition-colors cursor-pointer disabled:opacity-60"
    : "flex min-h-11 min-w-11 items-center justify-center gap-1.5 px-3 py-1.5 rounded-lg bg-zinc-800 border border-zinc-700 text-zinc-300 text-xs font-semibold hover:bg-zinc-700 transition-all disabled:opacity-60 cursor-pointer";

  return (
    <div className={iconOnly ? "inline-flex items-center" : ""}>
      <button onClick={handleClick} disabled={loading} title={t("Factuur e-mailen")} aria-label={t("Factuur e-mailen")} className={buttonClass}>
        {loading ? (
          <div className="size-3.5 rounded-full border-2 border-brand border-t-transparent animate-spin" />
        ) : (
          <Mail className="size-3.5" />
        )}
        {!iconOnly && <span className="hidden sm:inline">{t("Mailen")}</span>}
      </button>
      {error && <p role="alert" className="text-xs text-rose-400 mt-1">{error}</p>}
      {open && invoice && (
        <CashflowEmailInvoiceModal
          invoice={invoice}
          onClose={() => setOpen(false)}
          onSent={onSent}
        />
      )}
    </div>
  );
}
