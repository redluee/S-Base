"use client";

import { invoicePdfFilename } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { api, type CashflowInvoiceFull, type CashflowInvoiceSummary } from "@/lib/api";
import { downloadBlob } from "@/lib/download";
import { keepPlace } from "@/lib/keep-place";
import { t } from "@/lib/lang";
import { buildInvoicePDFBlob } from "../cashflow-pdf-builder";
import { InfoWindow } from "../form-window";
import { SECONDARY_BUTTON } from "../styles";
import { useToast } from "../toast";
import { EmailWindow } from "./email-window";
import { invoiceWarnings } from "./invoice-warnings";
import { MissingList } from "./missing-list";
import { PaidWindow } from "./paid-window";

type Invoice = CashflowInvoiceSummary | CashflowInvoiceFull;
type OpenWindow =
  | { kind: "paid"; invoice: Invoice }
  | { kind: "mail"; invoice: CashflowInvoiceFull }
  /** Something is missing on the invoice; `proceed` does what was asked anyway. */
  | { kind: "incomplete"; invoice: CashflowInvoiceFull; proceedLabel: string; proceed: () => void };

export interface InvoiceActions {
  askPaid: (invoice: Invoice) => void;
  markUnpaid: (invoice: Invoice) => void;
  markSent: (invoice: Invoice) => void;
  mail: (invoice: Invoice) => void;
  download: (invoice: Invoice) => void;
  remove: (invoice: Invoice) => void;
}

const inFull = (invoice: Invoice) =>
  "lines" in invoice ? Promise.resolve(invoice) : api.cashflow.invoices.get(invoice.id);

/** Everything that can be done with an invoice, from the overview, the list and its own page. Render `windows` once. */
export function useInvoiceActions({ report, onChange, onRemoved, onEdit }: {
  report: (err: unknown, fallbackKey: string) => void;
  onChange: (invoice: CashflowInvoiceFull) => void;
  onRemoved: (id: number) => void;
  /** For the invoice form, which is already under these windows. */
  onEdit?: () => void;
}) {
  const router = useRouter();
  const toast = useToast();
  const { confirm, dialog } = useConfirm();
  const [open, setOpen] = useState<OpenWindow | null>(null);
  const close = () => setOpen(null);
  const editHere =
    onEdit &&
    (() => {
      close();
      onEdit();
    });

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
    keepPlace();
    router.refresh();
  }

  /** Says what changed about the status, and offers to turn that back. */
  function statusChanged(before: Invoice, after: CashflowInvoiceFull, message: string) {
    close();
    changed(after);
    toast(t(message, { number: after.invoiceNumber }), {
      label: t("cashflow.undo"),
      run: () =>
        void attempt(async () => {
          const status = before.status === "overdue" ? "sent" : before.status;
          const { datePaid, dateCreated } = before;
          // The date of an invoice that was sent stays as it is, and with it the agreed due date.
          const input = status === "draft" ? { status, datePaid, dateCreated } : { status, datePaid };
          changed(await api.cashflow.invoices.update(before.id, input));
        }),
    });
  }

  const markSent = (invoice: CashflowInvoiceFull) =>
    attempt(async () => {
      const dateCreated = invoice.dateCreated ?? new Date(today()).getTime();
      const after = await api.cashflow.invoices.update(invoice.id, { status: "sent", dateCreated });
      statusChanged(invoice, after, "cashflow.toast.markedSent");
    });

  const savePdf = (invoice: CashflowInvoiceFull) =>
    attempt(async () => {
      toast(t("cashflow.toast.pdf"));
      downloadBlob(await buildInvoicePDFBlob(invoice), invoicePdfFilename(invoice.invoiceNumber));
    }, "cashflow.pdfFailed");

  /** First shows what is missing on the invoice, if anything is. */
  const whenComplete = (invoice: Invoice, proceedLabel: string, proceed: (invoice: CashflowInvoiceFull) => Promise<void>) =>
    void attempt(async () => {
      const full = await inFull(invoice);
      if (invoiceWarnings(full).length === 0) return proceed(full);
      setOpen({
        kind: "incomplete",
        invoice: full,
        proceedLabel,
        proceed: () => {
          close();
          void proceed(full);
        },
      });
    });

  const actions: InvoiceActions = {
    askPaid: (invoice) => setOpen({ kind: "paid", invoice }),
    markUnpaid: (invoice) =>
      void attempt(async () => {
        const after = await api.cashflow.invoices.update(invoice.id, { status: "sent", datePaid: null });
        statusChanged(invoice, after, "cashflow.toast.unpaid");
      }),
    markSent: (invoice) => whenComplete(invoice, "cashflow.markSentAnyway", markSent),
    mail: (invoice) => void attempt(async () => setOpen({ kind: "mail", invoice: await inFull(invoice) })),
    download: (invoice) => whenComplete(invoice, "Toch downloaden", savePdf),
    remove: (invoice) =>
      void attempt(async () => {
        const sure = await confirm(t("cashflow.deleteInvoiceTitle", { number: invoice.invoiceNumber }), {
          description: t(invoice.status === "draft" ? "cashflow.deleteDraftText" : "cashflow.deleteInvoiceText"),
          confirmLabel: t("Verwijderen"),
        });
        if (!sure) return;
        await api.cashflow.invoices.delete(invoice.id);
        onRemoved(invoice.id);
        keepPlace();
        router.refresh();
        toast(t("cashflow.toast.invoiceDeleted", { number: invoice.invoiceNumber }));
      }),
  };

  const windows = (
    <>
      {dialog}
      {open?.kind === "paid" && (
        <PaidWindow
          invoice={open.invoice}
          onClose={close}
          onSaved={(after) =>
            statusChanged(open.invoice, after, open.invoice.status === "paid" ? "cashflow.toast.paidDate" : "cashflow.toast.paid")
          }
        />
      )}
      {open?.kind === "mail" && (
        <EmailWindow
          invoice={open.invoice}
          onClose={close}
          onEdit={editHere}
          onSent={(invoice, message) => {
            close();
            changed(invoice);
            toast(message);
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
              <Button variant="outline" className={SECONDARY_BUTTON} onClick={close}>
                {t("Annuleren")}
              </Button>
              <Button variant="outline" className={SECONDARY_BUTTON} onClick={open.proceed}>
                {t(open.proceedLabel)}
              </Button>
            </>
          }
        >
          <MissingList warnings={invoiceWarnings(open.invoice)} invoice={open.invoice} onEdit={editHere} />
        </InfoWindow>
      )}
    </>
  );

  return { actions, windows };
}
