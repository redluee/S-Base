"use client";

import { useEffect, useState } from "react";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { PdfView } from "../pdf-view";

/** Makes and draws the PDF of an invoice, and makes it again when the invoice is another one. */
export function InvoicePdf({ invoice, onReady }: { invoice: CashflowInvoiceFull; onReady?: (pdf: Blob) => void }) {
  const [made, setMade] = useState<{ of: CashflowInvoiceFull; pdf: Blob | null } | null>(null);
  useEffect(() => {
    let current = true;
    buildInvoicePDFBlob(invoice).then(
      (pdf) => {
        if (!current) return;
        setMade({ of: invoice, pdf });
        onReady?.(pdf);
      },
      () => current && setMade({ of: invoice, pdf: null }),
    );
    return () => {
      current = false;
    };
  }, [invoice, onReady]);
  if (made?.of === invoice && !made.pdf) return <p className="py-16 text-center text-sm text-fin-danger">{t("cashflow.pdfFailed")}</p>;
  return <PdfView source={made?.pdf ?? null} label={t("cashflow.pdfOf", { number: invoice.invoiceNumber })} />;
}
