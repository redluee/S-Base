"use client";

import { today } from "@backend/shared/dates";
import { CalendarRange, Hash } from "lucide-react";
import { useRef } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDate } from "../../cashflow-format";
import { Disclosure } from "../../disclosure";
import { Field, SelectInput, TextInput } from "../../field";
import { SECTIONS, STATUS_LOOKS } from "../../hues";
import { GROUP, TEXT_BUTTON } from "../../styles";
import { earlyPaymentHint } from "../invoice-utils";
import { isTermPassed, numberSummary, periodSummary, STATUS_NAMES, statusSummary } from "./form-summaries";
import { type InvoiceValues, toTs } from "./invoice-form-utils";
import { KorFields } from "./kor-fields";
import { SenderFields } from "./sender-fields";
import type { InvoiceForm } from "./use-invoice-form";

const STATUSES: InvoiceValues["status"][] = ["draft", "sent", "paid"];

function ProjectFields({ form }: { form: InvoiceForm }) {
  const { values, set } = form;
  return (
    <div className="space-y-4">
      <Field label={t("Project")}>
        <SelectInput value={values.projectId} onChange={(event) => form.chooseProject(Number(event.target.value) || "")}>
          <option value="">{t("cashflow.noProject")}</option>
          {form.projects.map((item) => (
            <option key={item.id} value={item.id}>
              {values.clientId ? item.name : `${item.name} (${item.clientName})`}
            </option>
          ))}
        </SelectInput>
      </Field>
      {!form.project && (
        <Field label={t("cashflow.subject")} hint={t("cashflow.subjectHint")}>
          <TextInput placeholder={t("cashflow.subjectExample")} value={values.name} onChange={(event) => set({ name: event.target.value })} />
        </Field>
      )}
    </div>
  );
}

function NumberFields({ form }: { form: InvoiceForm }) {
  const { values, set, errors, paymentDueDate } = form;
  const dateField = useRef<HTMLInputElement>(null);
  return (
    <div className="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
      <Field label={t("Factuurnummer")} error={errors.invoiceNumber}>
        <TextInput autoComplete="off" value={values.invoiceNumber} onChange={(event) => set({ invoiceNumber: event.target.value })} />
      </Field>
      <div>
        <Field label={t("Factuurdatum")} error={errors.dateCreated}>
          <TextInput ref={dateField} type="date" value={values.dateCreated} onChange={(event) => set({ dateCreated: event.target.value })} />
        </Field>
        {isTermPassed(values.status, paymentDueDate) && (
          <button
            type="button"
            onClick={() => {
              set({ dateCreated: today() });
              dateField.current?.focus();
            }}
            className={cn(TEXT_BUTTON, "-ml-3")}
          >
            {t("cashflow.dateToToday")}
          </button>
        )}
      </div>
      <div className="space-y-1 sm:col-span-2">
        <p className="flex flex-wrap justify-between gap-x-4 text-sm" aria-live="polite">
          <span className="text-fin-muted">{t("cashflow.dueDate")}</span>
          <span className="font-medium text-fin-fg">{formatDate(paymentDueDate, "long")}</span>
        </p>
        <p className="text-fin-meta text-fin-muted">{form.paymentDueHint}</p>
      </div>
    </div>
  );
}

function PeriodFields({ form }: { form: InvoiceForm }) {
  const { values, set } = form;
  return (
    <div className="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
      <Field
        label={t("Dienstverlening")}
        hint={values.automaticPeriod && t("Vul bij elke factuurregel een datum in. Kortingsregels tellen niet mee.")}
      >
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
    </div>
  );
}

function StatusFields({ form }: { form: InvoiceForm }) {
  const { values, set, errors, savedInvoice } = form;
  return (
    <div className="grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
      <Field label={t("Status")}>
        <SelectInput
          value={values.status}
          onChange={(event) => {
            const status = STATUSES.find((value) => value === event.target.value) ?? "draft";
            set({ status, ...(status === "paid" && !values.datePaid && { datePaid: today() }) });
          }}
        >
          {STATUSES.map((status) => (
            <option key={status} value={status}>
              {t(STATUS_NAMES[status])}
            </option>
          ))}
        </SelectInput>
      </Field>
      {values.status === "paid" && (
        <Field label={t("Datum van betaling")} error={errors.datePaid} hint={earlyPaymentHint(values.datePaid, toTs(values.dateCreated))}>
          <TextInput type="date" max={today()} value={values.datePaid} onChange={(event) => set({ datePaid: event.target.value })} />
        </Field>
      )}
      {savedInvoice?.mailedAt && (
        <p className="text-fin-meta text-fin-muted sm:col-span-2">
          {t("cashflow.alreadyMailed", { date: formatDate(savedInvoice.mailedAt, "long") })}
        </p>
      )}
      {savedInvoice?.remindedAt && (
        <p className="text-fin-meta text-fin-muted sm:col-span-2">
          {t("cashflow.lastReminded", { date: formatDate(savedInvoice.remindedAt, "long") })}
        </p>
      )}
    </div>
  );
}

/** What is right by itself on most invoices: folded, with its value in view. */
export function SettingsSection({ form }: { form: InvoiceForm }) {
  const { values, project, gaps } = form;
  return (
    <section aria-label={t("Factuurdetails")} className={GROUP}>
      <Disclosure label={t("cashflow.projectAndSubject")} look={SECTIONS.projects} value={project?.name || values.name.trim()}>
        <ProjectFields form={form} />
      </Disclosure>
      <Disclosure label={t("cashflow.numberAndDate")} look={{ icon: Hash, hue: "green" }} {...numberSummary(values, form.paymentDueDate, gaps)}>
        <NumberFields form={form} />
      </Disclosure>
      <Disclosure label={t("cashflow.period")} look={{ icon: CalendarRange, hue: "violet" }} {...periodSummary(values, form.lines, form.openLine)}>
        <PeriodFields form={form} />
      </Disclosure>
      <Disclosure label={t("Status")} look={STATUS_LOOKS[values.status]} {...statusSummary(values, form.savedInvoice)}>
        <StatusFields form={form} />
      </Disclosure>
      <KorFields form={form} />
      <SenderFields form={form} />
    </section>
  );
}
