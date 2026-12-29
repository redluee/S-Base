"use client";

import { computePaymentDueDate, DEFAULT_PAYMENT_TERM_DAYS, keepsPaymentDueDate, sumAmounts } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useState } from "react";
import { api, ApiError, apiErrorMessage, type CashflowClient, type CashflowInvoiceFull, type CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import {
  formFingerprint,
  type InvoiceLine,
  type InvoiceValues,
  lineAmounts,
  linesOf,
  newLine,
  toInvoiceInput,
  toTs,
  valuesOf,
  withClientRate,
} from "./invoice-form-utils";

export type InvoiceField = "clientId" | "invoiceNumber" | "lines";

const FIELD_OF_ERROR: Record<string, InvoiceField> = {
  "cashflow.invoiceNumberRequired": "invoiceNumber",
  "cashflow.invoiceNumberInUse": "invoiceNumber",
  "cashflow.clientRequired": "clientId",
  "cashflow.clientNotFound": "clientId",
};

function blankValues(invoiceNumber: string, tradeNameIds: number[]): InvoiceValues {
  return {
    clientId: "",
    projectId: "",
    // With one trade name there is nothing to choose, and forgetting it leaves the invoice without a sender.
    tradeNameId: tradeNameIds.length === 1 ? tradeNameIds[0] : "",
    invoiceNumber,
    name: "",
    dateCreated: today(),
    dateService: "",
    automaticPeriod: true,
    status: "draft",
    datePaid: "",
    isKor: true,
  };
}

const FIRST_LINE = "first";

/** The state and the rules of the invoice form. */
export function useInvoiceForm({ invoice, clients, projects, tradeNameIds, nextNumber, startWith }: {
  invoice: CashflowInvoiceFull | null;
  clients: CashflowClient[];
  projects: CashflowProject[];
  tradeNameIds: number[];
  nextNumber: string;
  /** What the page that opened the form already knew. */
  startWith: { clientId?: number; projectId?: number };
}) {
  const [allClients, setAllClients] = useState(clients);
  const clientOf = (id: number | "") => allClients.find((client) => client.id === Number(id));
  const projectOf = (id: number | "") => projects.find((project) => project.id === Number(id));

  const [initial] = useState(() => {
    if (invoice) return { values: valuesOf(invoice), lines: invoice.lines.length > 0 ? linesOf(invoice) : [newLine(clientOf(invoice.clientId)?.standardRate, FIRST_LINE)] };
    const project = projectOf(startWith.projectId ?? "");
    const client = clientOf(project?.clientId ?? startWith.clientId ?? "");
    const blank = blankValues(nextNumber, tradeNameIds);
    return {
      values: { ...blank, clientId: client?.id ?? "", projectId: project?.id ?? "", tradeNameId: project?.tradeNameId ?? blank.tradeNameId } as InvoiceValues,
      lines: [newLine(client?.standardRate, FIRST_LINE)],
    };
  });
  const [values, setValues] = useState(initial.values);
  const [lines, setLines] = useState(initial.lines);
  const [savedAs, setSavedAs] = useState(() => formFingerprint(initial.values, initial.lines));
  const [savedInvoice, setSavedInvoice] = useState(invoice);
  const [errors, setErrors] = useState<Partial<Record<InvoiceField, string>>>({});
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);

  const client = clientOf(values.clientId);
  const rate = client?.standardRate;
  const amounts = lineAmounts(lines);
  const invoiceDate = toTs(values.dateCreated);
  const paymentTermDays = client?.paymentTermDays ?? DEFAULT_PAYMENT_TERM_DAYS;
  const keepsDueDate =
    !!savedInvoice && keepsPaymentDueDate(savedInvoice, { clientId: Number(values.clientId), dateCreated: invoiceDate });

  function set(change: Partial<InvoiceValues>) {
    setValues((current) => ({ ...current, ...change }));
    setErrors((shown) => Object.fromEntries(Object.entries(shown).filter(([field]) => !(field in change))));
  }

  function chooseClient(next: CashflowClient | null) {
    const project = projectOf(values.projectId);
    set({ clientId: next?.id ?? "", projectId: project && project.clientId === next?.id ? project.id : "" });
    if (next) setLines((current) => withClientRate(current, rate, next.standardRate));
  }

  function chooseProject(id: number | "") {
    const project = projectOf(id);
    if (!project) return set({ projectId: "" });
    if (project.clientId !== values.clientId) setLines((current) => withClientRate(current, rate, clientOf(project.clientId)?.standardRate));
    set({ projectId: project.id, clientId: project.clientId, tradeNameId: project.tradeNameId ?? values.tradeNameId });
  }

  function clientCreated(created: CashflowClient) {
    setAllClients((current) => [...current, created]);
    chooseClient(created);
  }

  function addLine(): string {
    const line = newLine(rate);
    setLines((current) => [...current, line]);
    setErrors((shown) => ({ ...shown, lines: undefined }));
    return line.localId;
  }

  function changeLine(localId: string, change: (line: InvoiceLine) => InvoiceLine) {
    setLines((current) => current.map((line) => (line.localId === localId ? change(line) : line)));
    setErrors((shown) => ({ ...shown, lines: undefined }));
  }

  function removeLine(localId: string) {
    setLines((current) => (current.length > 1 ? current.filter((line) => line.localId !== localId) : [newLine(rate)]));
  }

  /** Null when it was not saved; the reason is then shown. */
  async function save({ toSend = false } = {}): Promise<CashflowInvoiceFull | null> {
    const input = toInvoiceInput(values, lines);
    const missing: typeof errors = {
      ...(!values.clientId && { clientId: t("Selecteer een klant.") }),
      ...(!input.invoiceNumber && { invoiceNumber: t("Factuurnummer is verplicht.") }),
      ...((toSend || values.status !== "draft") && input.lines?.length === 0 && { lines: t("cashflow.linesRequired") }),
    };
    setError("");
    setErrors(missing);
    if (Object.keys(missing).length > 0) return null;

    setSaving(true);
    try {
      const saved = savedInvoice
        ? await api.cashflow.invoices.update(savedInvoice.id, input)
        : await api.cashflow.invoices.create(input);
      setSavedInvoice(saved);
      setSavedAs(formFingerprint(values, lines));
      return saved;
    } catch (err) {
      const message = apiErrorMessage(err, "cashflow.actionFailed");
      const field = err instanceof ApiError ? FIELD_OF_ERROR[err.key] : undefined;
      if (field) setErrors({ [field]: message });
      else setError(message);
      return null;
    } finally {
      setSaving(false);
    }
  }

  return {
    values,
    set,
    lines,
    amounts,
    total: sumAmounts(amounts),
    rate,
    clients: allClients,
    projects: projects.filter((project) => !values.clientId || project.clientId === values.clientId),
    errors,
    error,
    saving,
    savedInvoice,
    dirty: formFingerprint(values, lines) !== savedAs,
    paymentDueDate: keepsDueDate ? savedInvoice.paymentDueDate : computePaymentDueDate(invoiceDate, paymentTermDays),
    paymentDueHint: keepsDueDate
      ? t("cashflow.paymentDueKept")
      : t("cashflow.paymentDueHint", { days: String(paymentTermDays) }),
    chooseClient,
    chooseProject,
    clientCreated,
    addLine,
    changeLine,
    removeLine,
    save,
  };
}

export type InvoiceForm = ReturnType<typeof useInvoiceForm>;
