"use client";

import { Check, Copy } from "lucide-react";
import type { ReactNode } from "react";
import { useCopy } from "@/components/motion/use-copy";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate } from "../../cashflow-format";
import { formatServicePeriod, getServicePeriod } from "../../cashflow-service-period";
import { CARD, FOCUS, SECTION_TITLE } from "../../styles";

function Facts({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="p-4">
      <h2 className={SECTION_TITLE}>{title}</h2>
      <dl className="mt-2 space-y-2 text-sm">{children}</dl>
    </section>
  );
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-[0.8125rem] text-muted-foreground">{label}</dt>
      <dd className="text-foreground wrap-anywhere">{children}</dd>
    </div>
  );
}

function CopyFact({ label, value }: { label: string; value: string }) {
  const { state, copy } = useCopy();
  const copied = state === "copied";
  const Icon = copied ? Check : Copy;
  return (
    <Fact label={label}>
      <span className="flex items-center justify-between gap-2">
        {value}
        <button
          type="button"
          onClick={() => void copy(value)}
          aria-label={t("cashflow.copyValue", { label })}
          title={t("cashflow.copyValue", { label })}
          className={cn(
            "-my-2 -mr-2 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:text-foreground sm:size-9 pointer-coarse:size-11",
            FOCUS,
          )}
        >
          <Icon className={cn("size-4", copied && "text-brand")} aria-hidden="true" />
        </button>
        <span role="status" className="sr-only">
          {copied ? t("common.copy.copied") : state === "failed" ? t("common.copy.failed") : ""}
        </span>
      </span>
    </Fact>
  );
}

const LINK = cn("rounded underline decoration-muted-foreground/60 underline-offset-4 hover:decoration-foreground", FOCUS);

/** Everything about an invoice besides its lines: how it is paid, for whom, and the dates. */
export function InvoiceFacts({ invoice }: { invoice: CashflowInvoiceFull }) {
  const period = getServicePeriod(invoice);
  const isPeriod = period && period.start !== period.end;
  return (
    <div className={cn(CARD, "divide-y divide-border")}>
      <Facts title={t("cashflow.payment")}>
        {invoice.tradeNameIban && <CopyFact label={t("IBAN")} value={invoice.tradeNameIban} />}
        <CopyFact label={t("Betalingsreferentie")} value={invoice.invoiceNumber} />
        <Fact label={t("cashflow.dueDate")}>{formatDate(invoice.paymentDueDate, "long")}</Fact>
        {invoice.datePaid && <Fact label={t("Datum van betaling")}>{formatDate(invoice.datePaid, "long")}</Fact>}
      </Facts>
      {invoice.tradeNameDisplay && (
        <Facts title={t("cashflow.sender")}>
          <Fact label={t("cashflow.name")}>{invoice.tradeNameDisplay}</Fact>
          {invoice.tradeNameAddress && <Fact label={t("Adres")}>{invoice.tradeNameAddress}</Fact>}
          {invoice.tradeNameKvk && <Fact label={t("KVK-nummer")}>{invoice.tradeNameKvk}</Fact>}
          {invoice.tradeNameVat && <Fact label={t("BTW-nummer")}>{invoice.tradeNameVat}</Fact>}
        </Facts>
      )}
      <Facts title={t("Klant")}>
        <Fact label={t("cashflow.name")}>{invoice.clientName}</Fact>
        {invoice.clientAddress && <Fact label={t("Adres")}>{invoice.clientAddress}</Fact>}
        {invoice.clientEmail && (
          <Fact label={t("cashflow.email")}>
            <a href={`mailto:${invoice.clientEmail}`} className={cn(LINK, "inline-flex items-center pointer-coarse:min-h-11")}>
              {invoice.clientEmail}
            </a>
          </Fact>
        )}
        {invoice.clientKvk && <Fact label={t("KVK-nummer")}>{invoice.clientKvk}</Fact>}
      </Facts>
      <Facts title={t("Factuurdetails")}>
        <Fact label={t("Factuurdatum")}>{formatDate(invoice.dateCreated, "long")}</Fact>
        <Fact label={t(isPeriod ? "Periode van dienstverlening" : "Datum van dienstverlening")}>{formatServicePeriod(period)}</Fact>
        {invoice.mailedAt && <Fact label={t("cashflow.mailedOn")}>{formatDate(invoice.mailedAt, "long")}</Fact>}
        {invoice.remindedAt && <Fact label={t("cashflow.reminderMailedOn")}>{formatDate(invoice.remindedAt, "long")}</Fact>}
        <Fact label={t("KOR (Kleineondernemersregeling)")}>{t(invoice.isKor ? "Van toepassing" : "Niet van toepassing")}</Fact>
      </Facts>
    </div>
  );
}
