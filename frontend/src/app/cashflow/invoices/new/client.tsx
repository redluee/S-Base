"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { t } from "@/lib/lang";
import { api, ApiError, apiErrorMessage } from "@/lib/api";
import type { CashflowClient, CashflowInvoiceFull, CashflowProject, CashflowTradeName } from "@/lib/api";
import { computePaymentDueDate, DEFAULT_PAYMENT_TERM_DAYS, type InvoiceStatus } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { Send } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  toTs,
  toDate,
  recalculateLines,
  toLineInput,
  type InvoiceLine,
  type LineType,
  type DiscountType,
} from "./invoice-form-utils";
import { formatServicePeriod, getServicePeriod } from "../../cashflow-service-period";
import { ClientSection } from "./client-section";
import { DetailsSection } from "./details-section";
import { LinesSection } from "./lines-section";
import { useActionError } from "@/lib/use-action-error";
import { InlineAlert } from "@/components/ui/inline-alert";
import { CashflowEmailInvoiceModal } from "../../cashflow-email-modal";

function linesFromInvoice(inv: CashflowInvoiceFull): InvoiceLine[] {
  return recalculateLines(inv.lines.map(l => ({
    localId: crypto.randomUUID(),
    date: toDate(l.date),
    taskDescription: l.taskDescription,
    quantity: l.quantity,
    unitPrice: l.unitPrice,
    totalCost: l.totalCost,
    type: l.type,
    discountType: l.discountType ?? "percentage",
    discountValue: l.discountValue ?? 0,
  })));
}

function emptyLines(): InvoiceLine[] {
  return [
    {
      localId: crypto.randomUUID(),
      date: "",
      taskDescription: "",
      quantity: "",
      unitPrice: 0,
      totalCost: 0,
      type: "hours",
      discountType: "percentage",
      discountValue: 0,
    },
  ];
}

export function NewInvoiceClient({
  editId,
  initialInvoice,
  initialClients,
  initialProjects,
  tradeNames,
  nextInvoiceNumber,
}: {
  editId: string | null;
  initialInvoice: CashflowInvoiceFull | null;
  initialClients: CashflowClient[];
  initialProjects: CashflowProject[];
  tradeNames: CashflowTradeName[];
  nextInvoiceNumber: string;
}) {
  const { error: actionError, report } = useActionError();
  const router = useRouter();
  const inv = initialInvoice;

  const [clients, setClients] = useState<CashflowClient[]>(initialClients);
  const projects = initialProjects;
  const [saving, setSaving] = useState(false);
  const [savedId, setSavedId] = useState<number | null>(editId ? Number(editId) : null);
  const [emailInvoice, setEmailInvoice] = useState<CashflowInvoiceFull | null>(null);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string | undefined>>({});

  const [clientId, setClientId] = useState<number | "">(inv?.clientId ?? "");
  const [projectId, setProjectId] = useState<number | "">(inv?.projectId ?? "");
  const [tradeNameId, setTradeNameId] = useState<number | "">(inv?.tradeNameId ?? "");
  const [invoiceNumber, setInvoiceNumber] = useState(inv?.invoiceNumber ?? nextInvoiceNumber);
  const [invoiceName, setInvoiceName] = useState(inv?.name ?? "");
  const [dateCreated, setDateCreated] = useState(() =>
    inv?.dateCreated ? toDate(inv.dateCreated) : !inv || inv.status === "draft" ? today() : "",
  );
  const [dateService, setDateService] = useState(inv ? toDate(inv.dateService) : "");
  const [automaticServicePeriod, setAutomaticServicePeriod] = useState(inv ? inv.dateService == null : true);
  const [status, setStatus] = useState<InvoiceStatus>(inv?.status ?? "draft");
  const [datePaid, setDatePaid] = useState<string>(inv ? toDate(inv.datePaid) : "");
  const [isKor, setIsKor] = useState(inv?.isKor ?? true);
  const [lines, setLines] = useState<InvoiceLine[]>(() => (inv ? linesFromInvoice(inv) : emptyLines()));

  const [showNewClient, setShowNewClient] = useState(false);
  const [newClientName, setNewClientName] = useState("");
  const [newClientEmail, setNewClientEmail] = useState("");
  const [newClientAddress, setNewClientAddress] = useState("");
  const [newClientKvk, setNewClientKvk] = useState("");
  const [newClientRate, setNewClientRate] = useState("");
  const [creatingClient, setCreatingClient] = useState(false);

  const updateFirstLineRate = (rate: number | null | undefined) => {
    if (rate !== undefined && rate !== null) {
      setLines(prev => {
        if (prev.length === 0) return prev;
        const updated = [...prev];
        updated[0] = { ...updated[0], unitPrice: rate };
        return recalculateLines(updated);
      });
    }
  };

  const handleSelectClient = (selected: CashflowClient | null) => {
    if (!selected) {
      setClientId("");
      setProjectId("");
    } else {
      const cid = selected.id;
      setClientId(cid);
      if (selected.standardRate !== undefined && selected.standardRate !== null) {
        updateFirstLineRate(selected.standardRate);
      }
      if (projectId) {
        const currentProj = projects.find(item => item.id === Number(projectId));
        if (currentProj && currentProj.clientId !== cid) {
          setProjectId("");
        }
      }
    }
  };

  const handleProjectChange = (val: string) => {
    if (val === "") {
      setProjectId("");
    } else {
      const pid = Number(val);
      setProjectId(pid);
      const p = projects.find(item => item.id === pid);
      if (p) {
        setClientId(p.clientId);
        if (p.tradeNameId) {
          setTradeNameId(p.tradeNameId);
        }
        const client = clients.find(c => c.id === p.clientId);
        if (client?.standardRate !== undefined && client?.standardRate !== null) {
          updateFirstLineRate(client.standardRate);
        }
      }
    }
  };

  const filteredProjects = projects.filter(p => clientId ? p.clientId === Number(clientId) : true);
  const selectedClient = clients.find(c => c.id === Number(clientId));

  const paymentTermDays = selectedClient?.paymentTermDays ?? DEFAULT_PAYMENT_TERM_DAYS;
  const paymentDueDate = toDate(computePaymentDueDate(toTs(dateCreated), paymentTermDays));

  function addLine() {
    const rate = selectedClient?.standardRate ?? 0;
    setLines(prev => recalculateLines([...prev, {
      localId: crypto.randomUUID(),
      date: "",
      taskDescription: "",
      quantity: "",
      unitPrice: rate,
      totalCost: 0,
      type: "hours",
      discountType: "percentage",
      discountValue: 0,
    }]));
  }

  function updateLine(id: string, field: keyof InvoiceLine, value: LineType | DiscountType | string | number) {
    setLines(prev => {
      const updated = prev.map(l => {
        if (l.localId !== id) return l;
        return { ...l, [field]: value };
      });
      return recalculateLines(updated);
    });
  }

  function removeLine(id: string) {
    setLines(prev => recalculateLines(prev.filter(l => l.localId !== id)));
  }

  async function handleCreateClient() {
    if (!newClientName.trim()) return;
    setCreatingClient(true);
    try {
      const created = await api.cashflow.clients.create({
        name: newClientName.trim(),
        email: newClientEmail.trim() || null,
        address: newClientAddress.trim() || null,
        kvkNumber: newClientKvk.trim() || null,
        standardRate: newClientRate ? Number(newClientRate) : null,
      });
      setClients(prev => [...prev, created]);
      setClientId(created.id);
      setFieldErrors(prev => ({ ...prev, clientId: undefined }));
      if (created.standardRate !== undefined && created.standardRate !== null) {
        updateFirstLineRate(created.standardRate);
      }
      setShowNewClient(false);
      setNewClientName(""); setNewClientEmail(""); setNewClientAddress(""); setNewClientKvk(""); setNewClientRate("");
    } catch (err) {
    report(err, "cashflow.actionFailed");
  } finally {
      setCreatingClient(false);
    }
  }

  const total = lines.reduce((s, l) => s + l.totalCost, 0);

  async function saveInvoice(): Promise<CashflowInvoiceFull | null> {
    setError("");
    setFieldErrors({});

    const newFieldErrors: Record<string, string> = {};
    if (!invoiceNumber.trim()) newFieldErrors.invoiceNumber = t("Factuurnummer is verplicht.");
    if (!clientId) newFieldErrors.clientId = t("Selecteer een klant.");
    if (lines.length === 0) newFieldErrors.lines = t("Geen regels toegevoegd.");

    if (Object.keys(newFieldErrors).length > 0) {
      setFieldErrors(newFieldErrors);
      return null;
    }

    setSaving(true);
    try {
      const body = {
        clientId: Number(clientId),
        projectId: projectId ? Number(projectId) : null,
        tradeNameId: tradeNameId ? Number(tradeNameId) : null,
        invoiceNumber: invoiceNumber.trim(),
        name: invoiceName.trim() || null,
        dateCreated: toTs(dateCreated),
        dateService: automaticServicePeriod ? null : toTs(dateService),
        datePaid: status === "paid" ? (toTs(datePaid) ?? undefined) : null,
        status,
        isKor,
        lines: lines.map(toLineInput),
      };
      const saved = savedId
        ? await api.cashflow.invoices.update(savedId, body)
        : await api.cashflow.invoices.create(body);
      setSavedId(saved.id);
      return saved;
    } catch (e: unknown) {
      const translated = apiErrorMessage(e, "Fout bij opslaan.");
      const key = e instanceof ApiError ? e.key : "";
      if (key === "cashflow.invoiceNumberRequired" || key === "cashflow.invoiceNumberInUse") {
        setFieldErrors(prev => ({ ...prev, invoiceNumber: translated }));
      } else if (key === "cashflow.clientRequired" || key === "cashflow.clientNotFound") {
        setFieldErrors(prev => ({ ...prev, clientId: translated }));
      } else {
        setError(translated);
      }
      return null;
    } finally {
      setSaving(false);
    }
  }

  async function handleSubmit() {
    if (await saveInvoice()) router.push("/cashflow/invoices");
  }

  async function handleSend() {
    const saved = await saveInvoice();
    if (saved) setEmailInvoice(saved);
  }

  return (
    <div className="px-4 sm:px-6 py-6 max-w-4xl mx-auto space-y-6">
      <InlineAlert>{actionError}</InlineAlert>
      <h1 className="text-xl font-bold text-white">{editId ? t("Factuur bewerken") : t("Nieuwe factuur")}</h1>

      <ClientSection
        clientId={clientId}
        clients={clients}
        creatingClient={creatingClient}
        fieldErrors={fieldErrors}
        filteredProjects={filteredProjects}
        handleCreateClient={handleCreateClient}
        handleProjectChange={handleProjectChange}
        handleSelectClient={handleSelectClient}
        invoiceName={invoiceName}
        newClientAddress={newClientAddress}
        newClientEmail={newClientEmail}
        newClientKvk={newClientKvk}
        newClientName={newClientName}
        newClientRate={newClientRate}
        projectId={projectId}
        setInvoiceName={setInvoiceName}
        setNewClientAddress={setNewClientAddress}
        setNewClientEmail={setNewClientEmail}
        setNewClientKvk={setNewClientKvk}
        setNewClientName={setNewClientName}
        setNewClientRate={setNewClientRate}
        setShowNewClient={setShowNewClient}
        setTradeNameId={setTradeNameId}
        showNewClient={showNewClient}
        tradeNameId={tradeNameId}
        tradeNames={tradeNames}
      />
      <DetailsSection
        dateCreated={dateCreated}
        datePaid={datePaid}
        dateService={dateService}
        automaticServicePeriod={automaticServicePeriod}
        setAutomaticServicePeriod={setAutomaticServicePeriod}
        servicePeriodPreview={formatServicePeriod(getServicePeriod({
          dateService: automaticServicePeriod ? null : toTs(dateService),
          lines: lines.map(line => ({ date: toTs(line.date), type: line.type })),
        }))}
        fieldErrors={fieldErrors}
        setDateCreated={setDateCreated}
        paymentTermDays={paymentTermDays}
        invoiceNumber={invoiceNumber}
        isKor={isKor}
        paymentDueDate={paymentDueDate}
        setDatePaid={setDatePaid}
        setDateService={setDateService}
        setFieldErrors={setFieldErrors}
        setInvoiceNumber={setInvoiceNumber}
        setIsKor={setIsKor}
        setStatus={setStatus}
        status={status}
      />
      <LinesSection
        addLine={addLine}
        fieldErrors={fieldErrors}
        isKor={isKor}
        lines={lines}
        removeLine={removeLine}
        total={total}
        updateLine={updateLine}
      />
      {error && <p className="text-sm text-rose-400 bg-rose-500/10 border border-rose-500/20 rounded-lg px-4 py-2">{error}</p>}

      <div className="flex flex-col-reverse sm:flex-row gap-3 sm:justify-end">
        <Button
          type="button"
          onClick={() => router.push("/cashflow/invoices")}
          className="min-h-11 bg-zinc-800 hover:bg-zinc-700 text-zinc-300 text-sm cursor-pointer"
        >
          {t("Annuleer")}
        </Button>
        <Button
          type="button"
          onClick={() => handleSubmit()}
          disabled={saving}
          className="min-h-11 bg-zinc-800 hover:bg-zinc-700 text-white text-sm cursor-pointer"
        >
          {saving
            ? t("Bezig met opslaan...")
            : status === "draft"
            ? t("Opslaan als concept")
            : t("Opslaan")}
        </Button>
        <Button
          type="button"
          onClick={() => handleSend()}
          disabled={saving}
          className="min-h-11 bg-brand hover:bg-brand/90 text-black font-semibold text-sm cursor-pointer"
        >
          <Send className="size-4" />
          {t("Versturen")}
        </Button>
      </div>
      {emailInvoice && (
        <CashflowEmailInvoiceModal
          invoice={emailInvoice}
          onClose={() => setEmailInvoice(null)}
          onSent={sent => {
            setStatus(sent.status);
            router.push(`/cashflow/invoices/${sent.id}`);
          }}
        />
      )}
    </div>
  );
}
