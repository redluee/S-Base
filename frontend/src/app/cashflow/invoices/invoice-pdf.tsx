"use client";

import { useEffect, useState } from "react";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { PdfView } from "../pdf-view";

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
