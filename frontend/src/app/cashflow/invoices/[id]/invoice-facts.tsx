"use client";

import { CalendarDays, Check, Copy, Landmark, UserRound } from "lucide-react";
import { useCopy } from "@/components/motion/use-copy";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate } from "../../cashflow-format";
import { Disclosure } from "../../disclosure";
import { type Fact, Facts } from "../../facts";
import { type Look, SECTIONS } from "../../hues";
import { FOCUS, GROUP } from "../../styles";
import { isDueDateInView, periodText } from "./invoice-view";

function CopyValue({ label, value }: { label: string; value: string }) {
  const { state, copy } = useCopy();
  const copied = state === "copied";
  const Icon = copied ? Check : Copy;
  return (
    <span className="flex items-center justify-end gap-1">
      {value}
      <button
        type="button"
        onClick={() => void copy(value)}
        aria-label={t("cashflow.copyValue", { label })}
        title={t("cashflow.copyValue", { label })}
        className={cn(
          "-my-3 -mr-3 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full text-fin-muted transition-colors hover:text-fin-fg",
          FOCUS,
        )}
      >
        <Icon key={state} className={cn("size-4", copied && "animate-cf-pop text-fin-accent")} aria-hidden="true" />
      </button>
      <span role="status" className="sr-only">
        {copied ? t("common.copy.copied") : state === "failed" ? t("common.copy.failed") : ""}
      </span>
    </span>
  );
}

const MAIL_LINK = cn(
  "-my-3 inline-flex min-h-11 items-center rounded underline decoration-fin-muted underline-offset-4 hover:decoration-fin-fg",
  FOCUS,
);

function Section({ label, look, value, facts }: { label: string; look: Look; value: string | null; facts: (Fact | false | null)[] }) {
  return (
    <Disclosure label={label} look={look} value={value}>
      <Facts facts={facts} className="-mx-4 -my-1 rounded-none" />
    </Disclosure>
  );
}

const missingAddress = (address: string | null): Fact => ({
  label: t("Adres"),
  value: address || t("cashflow.missing"),
  danger: !address,
});

/** Everything about an invoice that is not at the top of its page or in its lines, folded with the main value in view. */
export function InvoiceFacts({ invoice }: { invoice: CashflowInvoiceFull }) {
  const { tradeNameDisplay, tradeNameIban, clientEmail, projectName, name } = invoice;
  const period = periodText(invoice);
  return (
    <section aria-label={t("Factuurdetails")} className={GROUP}>
      <Section
        label={t("cashflow.payment")}
        look={{ icon: Landmark, hue: "green" }}
        value={tradeNameIban || invoice.invoiceNumber}
        facts={[
          tradeNameIban !== null && tradeNameIban !== "" && {
            label: t("IBAN"),
            value: <CopyValue label={t("IBAN")} value={tradeNameIban} />,
          },
          {
            label: t("Betalingsreferentie"),
            value: <CopyValue label={t("Betalingsreferentie")} value={invoice.invoiceNumber} />,
          },
        ]}
      />
      <Section
        label={t("Klant")}
        look={{ icon: UserRound, hue: "pink" }}
        value={clientEmail || invoice.clientAddress || invoice.clientName}
        facts={[
          missingAddress(invoice.clientAddress),
          {
            label: t("cashflow.emailShort"),
            value: clientEmail && (
              <a href={`mailto:${clientEmail}`} className={MAIL_LINK}>
                {clientEmail}
              </a>
            ),
          },
          { label: t("KVK-nummer"), value: invoice.clientKvk },
        ]}
      />
      {tradeNameDisplay && (
        <Section
          label={t("cashflow.sender")}
          look={SECTIONS.business}
          value={tradeNameDisplay}
          facts={[
            { label: t("cashflow.name"), value: tradeNameDisplay },
            missingAddress(invoice.tradeNameAddress),
            { label: t("KVK-nummer"), value: invoice.tradeNameKvk },
            { label: t("BTW-nummer"), value: invoice.tradeNameVat },
          ]}
        />
      )}
      <Section
        label={t("Factuurdetails")}
        look={{ icon: CalendarDays, hue: "cyan" }}
        value={invoice.dateCreated ? formatDate(invoice.dateCreated) : t("cashflow.withoutDate")}
        facts={[
          // Without a project it is at the top, next to the client.
          Boolean(projectName) && { label: t("cashflow.subject"), value: name },
          { label: t("Factuurdatum"), value: invoice.dateCreated && formatDate(invoice.dateCreated) },
          { label: t("cashflow.period"), value: period },
          !isDueDateInView(invoice) && {
            label: t("cashflow.dueDate"),
            value: invoice.paymentDueDate && formatDate(invoice.paymentDueDate),
          },
          { label: t("cashflow.mailedOn"), value: invoice.mailedAt && formatDate(invoice.mailedAt) },
          // Of an invoice that is late it is at the top, where the next one is sent.
          invoice.status !== "overdue" && {
            label: t("cashflow.reminderMailedOn"),
            value: invoice.remindedAt && formatDate(invoice.remindedAt),
          },
          { label: t("cashflow.withKor"), value: t(invoice.isKor ? "Van toepassing" : "Niet van toepassing") },
        ]}
      />
    </section>
  );
}
