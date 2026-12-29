"use client";

import { computePaymentDueDate, DEFAULT_PAYMENT_TERM_DAYS, keepsPaymentDueDate, sumAmounts } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useState } from "react";
import {
  api,
  ApiError,
  apiErrorMessage,
  type CashflowClient,
  type CashflowInvoiceFull,
  type CashflowProject,
  type CashflowTradeName,
} from "@/lib/api";
import { t } from "@/lib/lang";
import {
  formFingerprint,
  invoiceOf,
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

export type InvoiceField = "clientId" | "invoiceNumber" | "datePaid" | "lines";

const FIELD_OF_ERROR: Record<string, InvoiceField> = {
  "cashflow.invoiceNumberRequired": "invoiceNumber",
  "cashflow.invoiceNumberInUse": "invoiceNumber",
  "cashflow.clientRequired": "clientId",
  "cashflow.clientNotFound": "clientId",
};

function blankValues(invoiceNumber: string): InvoiceValues {
  return {
    clientId: "",
    projectId: "",
    tradeNameId: "",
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
export function useInvoiceForm({ invoice, clients, projects, tradeNames, nextNumber, startWith }: {
  invoice: CashflowInvoiceFull | null;
  clients: CashflowClient[];
  projects: CashflowProject[];
  tradeNames: CashflowTradeName[];
  nextNumber: string;
  /** What the page that opened the form already knew. */
  startWith: { clientId?: number; projectId?: number };
}) {
  const [allClients, setAllClients] = useState(clients);
  const [allTradeNames, setAllTradeNames] = useState(tradeNames);
  const clientOf = (id: number | "") => allClients.find((client) => client.id === Number(id));
  const projectOf = (id: number | "") => projects.find((project) => project.id === Number(id));

  /** Who sent the last invoice to this client. With one trade name there is nothing to choose. */
  const usualSender = (of: CashflowClient | null | undefined): number | "" =>
    of?.lastTradeNameId ?? (allTradeNames.length === 1 ? allTradeNames[0].id : "");

  const [initial] = useState((): { values: InvoiceValues; lines: InvoiceLine[] } => {
    if (invoice) {
      const savedRate = clientOf(invoice.clientId)?.standardRate;
      const savedLines = linesOf(invoice.lines, savedRate);
      return { values: valuesOf(invoice), lines: savedLines.length > 0 ? savedLines : [newLine(savedRate, FIRST_LINE)] };
    }
    const project = projectOf(startWith.projectId ?? "");
    const client = clientOf(project?.clientId ?? startWith.clientId ?? "");
    return {
      values: {
        ...blankValues(nextNumber),
        clientId: client?.id ?? "",
        projectId: project?.id ?? "",
        tradeNameId: project?.tradeNameId ?? usualSender(client),
      },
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
  const paymentDueDate = keepsDueDate ? savedInvoice.paymentDueDate : computePaymentDueDate(invoiceDate, paymentTermDays);
  const total = sumAmounts(amounts);

  function set(change: Partial<InvoiceValues>) {
    setValues((current) => ({ ...current, ...change }));
    setErrors((shown) => Object.fromEntries(Object.entries(shown).filter(([field]) => !(field in change))));
  }

  function chooseClient(next: CashflowClient | null) {
    const project = projectOf(values.projectId);
    const isOwnChoice = values.tradeNameId !== "" && values.tradeNameId !== usualSender(client);
    set({
      clientId: next?.id ?? "",
      projectId: project && project.clientId === next?.id ? project.id : "",
      tradeNameId: isOwnChoice ? values.tradeNameId : usualSender(next) || values.tradeNameId,
    });
    if (next) setLines((current) => withClientRate(current, next.standardRate));
  }

  function chooseProject(id: number | "") {
    const project = projectOf(id);
    if (!project) return set({ projectId: "" });
    if (project.clientId !== values.clientId) setLines((current) => withClientRate(current, clientOf(project.clientId)?.standardRate));
    set({ projectId: project.id, clientId: project.clientId, tradeNameId: project.tradeNameId ?? values.tradeNameId });
  }

  function clientCreated(created: CashflowClient) {
    setAllClients((current) => [...current, created]);
    chooseClient(created);
  }

  function tradeNameCreated(created: CashflowTradeName) {
    setAllTradeNames((current) => [...current, created]);
    set({ tradeNameId: created.id });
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
      ...(values.status === "paid" && values.datePaid > today() && { datePaid: t("cashflow.paidInFuture") }),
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
    total,
    rate,
    clients: allClients,
    tradeNames: allTradeNames,
    projects: projects.filter((project) => !values.clientId || project.clientId === values.clientId),
    errors,
    error,
    saving,
    savedInvoice,
    dirty: formFingerprint(values, lines) !== savedAs,
    paymentDueDate,
    paymentDueHint: keepsDueDate
      ? t("cashflow.paymentDueKept")
      : t("cashflow.paymentDueHint", { days: String(paymentTermDays) }),
    chooseClient,
    chooseProject,
    clientCreated,
    tradeNameCreated,
    addLine,
    changeLine,
    removeLine,
    save,
    /** What would be saved now, to show it before that. */
    preview: () =>
      invoiceOf(values, lines, {
        id: savedInvoice?.id ?? 0,
        client,
        project: projectOf(values.projectId),
        tradeName: allTradeNames.find((tradeName) => tradeName.id === values.tradeNameId),
        paymentDueDate,
      }),
  };
}

export type InvoiceForm = ReturnType<typeof useInvoiceForm>;
