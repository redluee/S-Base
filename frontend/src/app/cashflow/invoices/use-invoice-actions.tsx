"use client";

import { invoicePdfFilename } from "@backend/shared/cashflow";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { api, type CashflowInvoiceFull, type CashflowInvoiceSummary } from "@/lib/api";
import { downloadBlob } from "@/lib/download";
import { t } from "@/lib/lang";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { InfoWindow } from "../form-window";
import { PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { useToast } from "../toast";
import { EmailWindow } from "./email-window";
import { invoiceWarnings } from "./invoice-warnings";
import { MissingList } from "./missing-list";
import { PaidWindow } from "./paid-window";

type Invoice = CashflowInvoiceSummary | CashflowInvoiceFull;
type OpenWindow =
  | { kind: "paid"; invoice: Invoice }
  | { kind: "mail" | "incomplete"; invoice: CashflowInvoiceFull };

export interface InvoiceActions {
  askPaid: (invoice: Invoice) => void;
  mail: (invoice: Invoice) => void;
  download: (invoice: Invoice) => void;
  remove: (invoice: Invoice) => void;
}

const inFull = (invoice: Invoice) =>
  "lines" in invoice ? Promise.resolve(invoice) : api.cashflow.invoices.get(invoice.id);

/** Everything that can be done with an invoice, from the overview, the list and its own page. Render `windows` once. */
export function useInvoiceActions({ report, onChange, onRemoved }: {
  report: (err: unknown, fallbackKey: string) => void;
  onChange: (invoice: CashflowInvoiceFull) => void;
  onRemoved: (id: number) => void;
}) {
  const router = useRouter();
  const toast = useToast();
  const { confirm, dialog } = useConfirm();
  const [open, setOpen] = useState<OpenWindow | null>(null);
  const close = () => setOpen(null);

  async function attempt(action: () => Promise<void>, failure = "cashflow.actionFailed") {
    try {
      await action();
    } catch (err) {
      report(err, failure);
    }
  }

  function changed(invoice: CashflowInvoiceFull) {
    onChange(invoice);
    // Totals, counts and the year an invoice belongs to come from the server.
    router.refresh();
  }

  function paid(before: Invoice, after: CashflowInvoiceFull) {
    close();
    changed(after);
    toast(t(before.status === "paid" ? "cashflow.toast.paidDate" : "cashflow.toast.paid", { number: after.invoiceNumber }), {
      label: t("cashflow.undo"),
      run: () =>
        void attempt(async () => {
          const status = before.status === "overdue" ? "sent" : before.status;
          changed(await api.cashflow.invoices.update(before.id, { status, datePaid: before.datePaid }));
        }),
    });
  }

  const savePdf = (invoice: CashflowInvoiceFull) =>
    attempt(async () => {
      toast(t("cashflow.toast.pdf"));
      downloadBlob(await buildInvoicePDFBlob(invoice), invoicePdfFilename(invoice.invoiceNumber));
    }, "cashflow.pdfFailed");

  const actions: InvoiceActions = {
    askPaid: (invoice) => setOpen({ kind: "paid", invoice }),
    mail: (invoice) => void attempt(async () => setOpen({ kind: "mail", invoice: await inFull(invoice) })),
    download: (invoice) =>
      void attempt(async () => {
        const full = await inFull(invoice);
        if (invoiceWarnings(full).length > 0) setOpen({ kind: "incomplete", invoice: full });
        else await savePdf(full);
      }),
    remove: (invoice) =>
      void attempt(async () => {
        const sure = await confirm(t("cashflow.deleteInvoiceTitle", { number: invoice.invoiceNumber }), {
          description: t(invoice.status === "draft" ? "cashflow.deleteDraftText" : "cashflow.deleteInvoiceText"),
          confirmLabel: t("Verwijderen"),
        });
        if (!sure) return;
        await api.cashflow.invoices.delete(invoice.id);
        onRemoved(invoice.id);
        router.refresh();
        toast(t("cashflow.toast.invoiceDeleted", { number: invoice.invoiceNumber }));
      }),
  };

  const windows = (
    <>
      {dialog}
      {open?.kind === "paid" && (
        <PaidWindow invoice={open.invoice} onClose={close} onSaved={(after) => paid(open.invoice, after)} />
      )}
      {open?.kind === "mail" && (
        <EmailWindow
          invoice={open.invoice}
          onClose={close}
          onSent={(invoice, to) => {
            close();
            changed(invoice);
            toast(t("cashflow.toast.mailed", { number: invoice.invoiceNumber, to }));
          }}
        />
      )}
      {open?.kind === "incomplete" && (
        <InfoWindow
          title={t("cashflow.incompleteTitle")}
          subtitle={open.invoice.invoiceNumber}
          onClose={close}
          footer={
            <>
              <Button
                variant="outline"
                className={SECONDARY_BUTTON}
                onClick={() => {
                  close();
                  void savePdf(open.invoice);
                }}
              >
                {t("Toch downloaden")}
              </Button>
              <Button className={PRIMARY_BUTTON} onClick={() => router.push(`/cashflow/invoices/new?edit=${open.invoice.id}`)}>
                {t("cashflow.completeInvoice")}
              </Button>
            </>
          }
        >
          <MissingList warnings={invoiceWarnings(open.invoice)} />
        </InfoWindow>
      )}
    </>
  );

  return { actions, windows };
}
