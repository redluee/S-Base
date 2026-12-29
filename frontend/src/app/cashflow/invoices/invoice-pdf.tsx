"use client";

import { useEffect, useState } from "react";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { InfoWindow } from "../form-window";
import { PdfView } from "../pdf-view";
import { invoiceWarnings } from "./invoice-warnings";
import { MissingList } from "./missing-list";

/** Makes and draws the PDF of an invoice. */
export function InvoicePdf({ invoice, onReady }: { invoice: CashflowInvoiceFull; onReady?: (pdf: Blob) => void }) {
  const [pdf, setPdf] = useState<Blob | null>(null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let current = true;
    buildInvoicePDFBlob(invoice).then(
      (blob) => {
        if (!current) return;
        setPdf(blob);
        onReady?.(blob);
      },
      () => current && setFailed(true),
    );
    return () => {
      current = false;
    };
  }, [invoice, onReady]);
  if (failed) return <p className="py-16 text-center text-sm text-destructive">{t("cashflow.pdfFailed")}</p>;
  return <PdfView source={pdf} label={t("cashflow.pdfOf", { number: invoice.invoiceNumber })} />;
}

/** What the client will get, before anything was saved or sent. */
export function PreviewWindow({ invoice, onClose }: { invoice: CashflowInvoiceFull; onClose: () => void }) {
  return (
    <InfoWindow wide title={t("PDF-voorbeeld")} subtitle={invoice.invoiceNumber} onClose={onClose}>
      <div className="space-y-4">
        <MissingList warnings={invoiceWarnings(invoice)} />
        <InvoicePdf invoice={invoice} />
      </div>
    </InfoWindow>
  );
}
