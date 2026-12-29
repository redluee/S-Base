"use client";

import { computePaymentDueDate, DEFAULT_PAYMENT_TERM_DAYS, keepsPaymentDueDate, vatGroups } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { useState } from "react";
import {
  api,
  ApiError,
  apiErrorMessage,
  type CashflowClient,
  type CashflowInvoiceFull,
  type CashflowKorStatus,
  type CashflowProject,
  type CashflowTradeName,
} from "@/lib/api";
import { t } from "@/lib/lang";
import { invoiceWarnings } from "../invoice-warnings";
import {
  formFingerprint,
  type InvoiceLine,
  invoiceOf,
  type InvoiceProject,
  type InvoiceValues,
  isBlankLine,
  turnoverBeforeInvoice,
  lineAmounts,
  linesOf,
  newLine,
  nextLine,
  toInvoiceInput,
  toTs,
  usualSender,
  valuesOf,
  withClientRate,
} from "./invoice-form-utils";

export type InvoiceField = "clientId" | "invoiceNumber" | "dateCreated" | "datePaid" | "lines";

const FIELD_OF_ERROR: Record<string, InvoiceField> = {
  "cashflow.invoiceNumberRequired": "invoiceNumber",
  "cashflow.invoiceNumberInUse": "invoiceNumber",
  "cashflow.clientRequired": "clientId",
  "cashflow.clientNotFound": "clientId",
};

function blankValues(invoiceNumber: string, isKor: boolean): InvoiceValues {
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
    isKor,
  };
}

const FIRST_LINE = "first";

/** The list with this one in it, in place of an older version. */
const withItem = <T extends { id: number }>(items: T[], item: T) =>
  items.some(({ id }) => id === item.id) ? items.map((other) => (other.id === item.id ? item : other)) : [...items, item];

/** The state and the rules of the invoice form. */
export function useInvoiceForm({ invoice, clients, projects, tradeNames, nextNumber, kor, startWith }: {
  invoice: CashflowInvoiceFull | null;
  clients: CashflowClient[];
  projects: CashflowProject[];
  tradeNames: CashflowTradeName[];
  nextNumber: string;
  /** Whether the KOR applies to a new invoice, and what was charged with it. */
  kor: CashflowKorStatus;
  /** What the page that opened the form already knew. */
  startWith: { clientId?: number; projectId?: number };
}) {
  const [allClients, setAllClients] = useState(clients);
  const [allTradeNames, setAllTradeNames] = useState(tradeNames);
  const clientOf = (id: number | "") => allClients.find((client) => client.id === Number(id));
  const projectOf = (id: number | "") => projects.find((project) => project.id === Number(id));

  const [initial] = useState(() => {
    if (invoice) {
      const values = valuesOf(invoice);
      const client = clientOf(invoice.clientId);
      const savedLines = linesOf(invoice, client?.standardRate);
      return {
        values,
        lines: savedLines.length > 0 ? savedLines : [newLine(client?.standardRate, FIRST_LINE)],
        choseSender: values.tradeNameId !== "" && values.tradeNameId !== usualSender(allTradeNames, client, projectOf(values.projectId)),
      };
    }
    const project = projectOf(startWith.projectId ?? "");
    const client = clientOf(project?.clientId ?? startWith.clientId ?? "");
    return {
      values: {
        ...blankValues(nextNumber, kor.isActive),
        clientId: client?.id ?? ("" as const),
        projectId: project?.id ?? ("" as const),
        tradeNameId: usualSender(allTradeNames, client, project),
      },
      lines: [newLine(client?.standardRate, FIRST_LINE)],
      choseSender: false,
    };
  });
  const [values, setValues] = useState<InvoiceValues>(initial.values);
  const [lines, setLines] = useState<InvoiceLine[]>(initial.lines);
  const [openLine, setOpenLine] = useState(() => (isBlankLine(initial.lines[0]) ? initial.lines[0].localId : null));
  /** Chosen by hand. Any other sender follows the client and the project. */
  const [choseSender, setChoseSender] = useState(initial.choseSender);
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

  const offered: (InvoiceProject & { clientName: string })[] = projects.filter(
    (project) => !values.clientId || project.clientId === values.clientId,
  );
  // An invoice can have a project that the list does not offer, such as one of another client.
  if (savedInvoice?.projectId && savedInvoice.clientId === values.clientId && !offered.some(({ id }) => id === savedInvoice.projectId)) {
    const { projectId: id, projectName, projectLocation: location, clientName } = savedInvoice;
    offered.push({ id, name: projectName ?? "", location, clientName });
  }
  const project = offered.find(({ id }) => id === values.projectId);
  const tradeName = allTradeNames.find(({ id }) => id === values.tradeNameId);
  const preview = invoiceOf(values, lines, {
    id: savedInvoice?.id ?? 0,
    client,
    project,
    tradeName,
    paymentDueDate,
    turnoverBefore: turnoverBeforeInvoice(kor, values.dateCreated, savedInvoice),
  });

  function set(change: Partial<InvoiceValues>) {
    setValues((current) => ({ ...current, ...change }));
    setErrors((shown) => Object.fromEntries(Object.entries(shown).filter(([field]) => !(field in change))));
  }

  const senderFor = (of: CashflowClient | null | undefined, on: CashflowProject | null | undefined) =>
    choseSender ? values.tradeNameId : usualSender(allTradeNames, of, on);

  function chooseClient(next: CashflowClient | null) {
    const isSame = next?.id === values.clientId;
    const kept = isSame || (next && projectOf(values.projectId)?.clientId === next.id);
    set({
      clientId: next?.id ?? "",
      projectId: kept ? values.projectId : "",
      tradeNameId: senderFor(next, kept ? projectOf(values.projectId) : null),
    });
    if (next) setLines((current) => withClientRate(current, next.standardRate));
  }

  function chooseProject(id: number | "") {
    const next = projectOf(id);
    // Only a project that is offered for want of a client brings its own.
    if (!next || values.clientId) return set({ projectId: id, tradeNameId: senderFor(client, next) });
    const itsClient = clientOf(next.clientId);
    setLines((current) => withClientRate(current, itsClient?.standardRate));
    set({ projectId: next.id, clientId: next.clientId, tradeNameId: senderFor(itsClient, next) });
  }

  function chooseSender(tradeNameId: number | "") {
    setChoseSender(true);
    set({ tradeNameId });
  }

  /** A new client is chosen at once; of a changed one the rate and the payment term count from now on. */
  function clientSaved(saved: CashflowClient) {
    setAllClients((current) => withItem(current, saved));
    chooseClient(saved);
  }

  function tradeNameSaved(saved: CashflowTradeName) {
    setAllTradeNames((current) => withItem(current, saved));
    if (saved.id !== values.tradeNameId) chooseSender(saved.id);
  }

  function setLine(change: (current: InvoiceLine[]) => InvoiceLine[]) {
    setLines(change);
    setErrors((shown) => ({ ...shown, lines: undefined }));
  }

  function addLine(): string {
    const line = nextLine(lines, rate);
    setLine((current) => [...current, line]);
    setOpenLine(line.localId);
    return line.localId;
  }

  /** There is always a line to fill in. Gives the one that took the place of the removed line. */
  function removeLine(localId: string): string {
    const position = lines.findIndex((line) => line.localId === localId);
    const left = lines.filter((line) => line.localId !== localId);
    if (left.length === 0) left.push(newLine(rate));
    setLine(() => left);
    const next = left[Math.min(position, left.length - 1)];
    setOpenLine(isBlankLine(next) ? next.localId : null);
    return next.localId;
  }

  /** Null when it was not saved; the reason is then shown. */
  async function save({ toSend = false } = {}): Promise<CashflowInvoiceFull | null> {
    const input = toInvoiceInput(values, lines);
    const isPaid = values.status === "paid";
    const missing: typeof errors = {
      ...(!values.clientId && { clientId: t("Selecteer een klant.") }),
      ...((toSend || values.status !== "draft") && input.lines?.length === 0 && { lines: t("cashflow.linesRequired") }),
      ...(!input.invoiceNumber && { invoiceNumber: t("Factuurnummer is verplicht.") }),
      ...(toSend && !values.dateCreated && { dateCreated: t("cashflow.dateNeeded") }),
      ...(isPaid && !values.datePaid && { datePaid: t("cashflow.paidDateRequired") }),
      ...(isPaid && values.datePaid > today() && { datePaid: t("cashflow.paidInFuture") }),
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
    total: preview.total,
    vat: vatGroups(preview.lines),
    rate,
    openLine,
    setOpenLine,
    client,
    clients: allClients,
    tradeName,
    tradeNames: allTradeNames,
    project,
    projects: offered,
    errors,
    error,
    saving,
    savedInvoice,
    dirty: formFingerprint(values, lines) !== savedAs,
    paymentDueDate,
    paymentDueHint: keepsDueDate
      ? t("cashflow.paymentDueKept")
      : t("cashflow.paymentDueHint", { days: String(paymentTermDays) }),
    /** What the client would miss on it as it is now. */
    gaps: new Set(invoiceWarnings(preview).map(({ key }) => key)),
    chooseClient,
    chooseProject,
    chooseSender,
    clientSaved,
    tradeNameSaved,
    addLine,
    changeLine: (localId: string, change: (line: InvoiceLine) => InvoiceLine) =>
      setLine((current) => current.map((line) => (line.localId === localId ? change(line) : line))),
    removeLine,
    save,
    /** What would be saved now, to show it before that. */
    preview,
  };
}

export type InvoiceForm = ReturnType<typeof useInvoiceForm>;
