"use client";

import { today } from "@backend/shared/dates";
import { useId } from "react";
import { Switch } from "@/components/ui/switch";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate } from "../../cashflow-format";
import { formatServicePeriod, getServicePeriod } from "../../cashflow-service-period";
import { Field, SelectInput, TextInput } from "../../field";
import { CARD, SECTION_TITLE } from "../../styles";
import { earlyPaymentHint } from "../invoice-utils";
import { isBlankLine, type InvoiceValues, toTs } from "./invoice-form-utils";
import type { InvoiceForm } from "./use-invoice-form";

const STATUSES: [InvoiceValues["status"], string][] = [
  ["draft", "Concept"],
  ["sent", "Openstaand"],
  ["paid", "Betaald"],
];

function periodHint({ values, lines }: InvoiceForm): string {
  const filled = lines.filter((line) => !isBlankLine(line));
  const period = getServicePeriod({
    dateService: null,
    lines: filled.map((line) => ({ date: toTs(line.date), type: line.type })),
  });
  if (!values.automaticPeriod) return "";
  return period ? formatServicePeriod(period) : t("Vul bij elke factuurregel een datum in. Kortingsregels tellen niet mee.");
}

export function DetailsSection({ form }: { form: InvoiceForm }) {
  const { values, set, errors } = form;
  const korId = useId();
  return (
    <section aria-labelledby="invoice-details" className={cn(CARD, "space-y-4 p-4 sm:p-5")}>
      <h2 id="invoice-details" className={SECTION_TITLE}>
        {t("Factuurdetails")}
      </h2>
      <div className="grid items-start gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <Field label={t("Factuurnummer")} error={errors.invoiceNumber}>
          <TextInput
            autoComplete="off"
            value={values.invoiceNumber}
            onChange={(event) => set({ invoiceNumber: event.target.value })}
          />
        </Field>
        <Field label={t("Factuurdatum")}>
          <TextInput type="date" value={values.dateCreated} onChange={(event) => set({ dateCreated: event.target.value })} />
        </Field>
        <div className="space-y-1.5">
          <p className="text-[0.8125rem] leading-snug font-medium text-muted-foreground">{t("cashflow.dueDate")}</p>
          <p aria-live="polite" className="text-sm text-foreground sm:flex sm:min-h-9 sm:items-center sm:pointer-coarse:min-h-11">
            {formatDate(form.paymentDueDate, "long")}
          </p>
          <p className="text-[0.8125rem] text-muted-foreground">{form.paymentDueHint}</p>
        </div>
        <Field label={t("Dienstverlening")} hint={periodHint(form)}>
          <SelectInput
            value={values.automaticPeriod ? "automatic" : "manual"}
            onChange={(event) => set({ automaticPeriod: event.target.value === "automatic" })}
          >
            <option value="automatic">{t("cashflow.periodFromLines")}</option>
            <option value="manual">{t("cashflow.periodFixed")}</option>
          </SelectInput>
        </Field>
        {!values.automaticPeriod && (
          <Field label={t("Datum van dienstverlening")}>
            <TextInput type="date" value={values.dateService} onChange={(event) => set({ dateService: event.target.value })} />
          </Field>
        )}
        <Field label={t("Status")}>
          <SelectInput
            value={values.status}
            onChange={(event) => {
              const status = STATUSES.find(([value]) => value === event.target.value)?.[0] ?? "draft";
              set({ status, datePaid: status === "paid" ? values.datePaid || today() : "" });
            }}
          >
            {STATUSES.map(([value, label]) => (
              <option key={value} value={value}>
                {t(label)}
              </option>
            ))}
          </SelectInput>
        </Field>
        {values.status === "paid" && (
          <Field label={t("Datum van betaling")} error={errors.datePaid} hint={earlyPaymentHint(values.datePaid, toTs(values.dateCreated))}>
            <TextInput type="date" max={today()} value={values.datePaid} onChange={(event) => set({ datePaid: event.target.value })} />
          </Field>
        )}
        <div className="space-y-1.5">
          <p id={korId} className="text-[0.8125rem] leading-snug font-medium text-muted-foreground">
            {t("KOR (Kleineondernemersregeling)")}
          </p>
          <div className="flex min-h-9 items-center gap-3 pointer-coarse:min-h-11">
            <Switch checked={values.isKor} onCheckedChange={(isKor) => set({ isKor })} aria-labelledby={korId} />
            <span className="text-sm text-foreground">{t(values.isKor ? "Van toepassing" : "Niet van toepassing")}</span>
          </div>
          <p role="status" className="text-[0.8125rem] text-amber-200 empty:hidden">
            {!values.isKor && t("cashflow.noVatHint")}
          </p>
        </div>
      </div>
    </section>
  );
}
