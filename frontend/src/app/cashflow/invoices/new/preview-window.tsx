"use client";

import { invoicePdfFilename } from "@backend/shared/cashflow";
import { Download } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { CashflowInvoiceFull } from "@/lib/api";
import { downloadBlob } from "@/lib/download";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "../../form-window";
import { SECONDARY_BUTTON } from "../../styles";
import { InvoicePdf } from "../invoice-pdf";
import { invoiceWarnings } from "../invoice-warnings";
import { MissingList } from "../missing-list";

/** What the client will get, also before anything was saved, and that same PDF as a file. */
export function PreviewWindow({ invoice, onClose }: { invoice: CashflowInvoiceFull; onClose: () => void }) {
  const [pdf, setPdf] = useState<Blob | null>(null);
  return (
    <InfoWindow
      wide
      title={t("PDF-voorbeeld")}
      subtitle={invoice.invoiceNumber}
      onClose={onClose}
      footer={
        <Button
          variant="outline"
          disabled={!pdf}
          onClick={() => pdf && downloadBlob(pdf, invoicePdfFilename(invoice.invoiceNumber))}
          className={cn(SECONDARY_BUTTON, "flex-1 sm:flex-none")}
        >
          <Download aria-hidden="true" />
          {t("PDF downloaden")}
        </Button>
      }
    >
      <div className="space-y-4">
        <MissingList warnings={invoiceWarnings(invoice)} />
        <InvoicePdf invoice={invoice} onReady={setPdf} />
      </div>
    </InfoWindow>
  );
}
