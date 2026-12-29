"use client";

import { useRef, useState } from "react";
import { DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm, MAX_PAYMENT_TERM_DAYS, MIN_PAYMENT_TERM_DAYS } from "@backend/shared/cashflow";
import type { ClientInput } from "@backend/types/cashflow";
import { Eye, FileText, Loader2, Trash2, Upload } from "lucide-react";
import { Field } from "@/app/cashflow/field";
import { IconAction } from "@/app/cashflow/icon-action";
import { FormButtons } from "@/app/cashflow/records-page";
import { Input } from "@/components/ui/input";
import { api, apiErrorMessage, type CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";

export function ClientForm({
  initial,
  onSave,
  onCancel,
  loading,
}: {
  initial?: CashflowClient;
  onSave: (data: ClientInput) => void;
  onCancel: () => void;
  loading: boolean;
}) {
  const [name, setName] = useState(initial?.name ?? "");
  const [address, setAddress] = useState(initial?.address ?? "");
  const [email, setEmail] = useState(initial?.email ?? "");
  const [kvkNumber, setKvkNumber] = useState(initial?.kvkNumber ?? "");
  const [standardRate, setStandardRate] = useState(initial?.standardRate?.toString() ?? "");
  const [paymentTermDays, setPaymentTermDays] = useState(
    String(initial?.paymentTermDays ?? DEFAULT_PAYMENT_TERM_DAYS),
  );
  const [contractPdfPath, setContractPdfPath] = useState(initial?.contractPdfPath ?? "");
  const [contractPdfName, setContractPdfName] = useState(initial?.contractPdfName ?? "");
  const [uploadingContract, setUploadingContract] = useState(false);
  const [errors, setErrors] = useState<{ name?: string; term?: string; contract?: string }>({});
  const fileInputRef = useRef<HTMLInputElement>(null);

  async function handleFileUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.type !== "application/pdf" && !file.name.toLowerCase().endsWith(".pdf")) {
      setErrors({ contract: t("Alleen PDF-bestanden zijn toegestaan.") });
      return;
    }

    setErrors({});
    setUploadingContract(true);
    try {
      const res = await api.cashflow.upload(file, file.name);
      setContractPdfPath(res.filePath);
      setContractPdfName(file.name || res.originalName || t("Contract.pdf"));
    } catch (err) {
      setErrors({ contract: apiErrorMessage(err, "PDF uploaden mislukt") });
    } finally {
      setUploadingContract(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  }

  function handleRemoveContract() {
    setContractPdfPath("");
    setContractPdfName("");
  }

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const termDays = Number(paymentTermDays);
    const next = {
      name: name.trim() ? undefined : t("Klantnaam is verplicht."),
      term: isValidPaymentTerm(termDays) ? undefined : t("cashflow.paymentTermInvalid"),
    };
    setErrors(next);
    if (next.name || next.term) return;
    onSave({
      name: name.trim(),
      address: address.trim() || null,
      email: email.trim() || null,
      kvkNumber: kvkNumber.trim() || null,
      standardRate: standardRate ? Number(standardRate) : null,
      paymentTermDays: termDays,
      contractPdfPath: contractPdfPath.trim() || null,
      contractPdfName: contractPdfName.trim() || null,
    });
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-5 p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
      <h2 className="text-sm font-semibold text-white">{initial?.id ? t("Klant bewerken") : t("Klant aanmaken")}</h2>
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <Field label={t("Klantnaam")} error={errors.name} className="sm:col-span-2">
          <Input value={name} onChange={e => setName(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Bedrijfsnaam of naam")} />
        </Field>
        <Field label={t("Klantadres")} className="sm:col-span-2">
          <Input value={address} onChange={e => setAddress(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder={t("Straatnaam 1, 1234 AB Stad")} />
        </Field>
        <Field label={t("Klantemail")}>
          <Input type="email" value={email} onChange={e => setEmail(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder="info@bedrijf.nl" />
        </Field>
        <Field label={t("KVK-nummer")} optional>
          <Input value={kvkNumber} onChange={e => setKvkNumber(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder="12345678" />
        </Field>
        <Field label={t("Standaardtarief (€/uur)")}>
          <Input type="number" min="0" step="0.01" value={standardRate} onChange={e => setStandardRate(e.target.value)} className="bg-zinc-800 border-zinc-700" placeholder="75.00" />
        </Field>
        <Field label={t("Betaaltermijn (dagen)")} error={errors.term}>
          <Input
            type="number"
            inputMode="numeric"
            min={MIN_PAYMENT_TERM_DAYS}
            max={MAX_PAYMENT_TERM_DAYS}
            step="1"
            value={paymentTermDays}
            onChange={e => setPaymentTermDays(e.target.value)}
            className="bg-zinc-800 border-zinc-700"
          />
        </Field>

        <div className="space-y-2 sm:col-span-2 pt-2 border-t border-zinc-800/80">
          <p className="text-xs font-medium text-zinc-300 flex items-center gap-1.5">
            <FileText className="size-3.5 text-blue-400" />
            {t("Contract / Overeenkomst (PDF)")}
          </p>

          {contractPdfPath ? (
            <div className="flex items-center justify-between p-3 bg-zinc-800/80 border border-zinc-700 rounded-xl">
              <div className="flex items-center gap-3 min-w-0">
                <div className="p-2 rounded-lg bg-blue-500/20 text-blue-400">
                  <FileText className="size-4" />
                </div>
                <div className="min-w-0">
                  <p className="text-xs font-semibold text-white truncate">
                    {contractPdfName || t("Contract.pdf")}
                  </p>
                  <p className="text-[11px] text-zinc-400">{t("PDF document gekoppeld")}</p>
                </div>
              </div>
              <div className="flex shrink-0 items-center">
                <IconAction icon={Eye} label={t("Contract bekijken")} href={contractPdfPath} newTab />
                <IconAction icon={Upload} label={t("Contract wijzigen")} tone="view" onClick={() => fileInputRef.current?.click()} disabled={uploadingContract} />
                <IconAction icon={Trash2} label={t("Contract verwijderen")} tone="danger" onClick={handleRemoveContract} />
              </div>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              disabled={uploadingContract}
              className="group flex flex-col items-center justify-center w-full p-4 border border-dashed border-zinc-700 hover:border-blue-500/60 rounded-xl bg-zinc-800/40 hover:bg-zinc-800/70 transition-all cursor-pointer text-center focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
            >
              {uploadingContract ? (
                <div className="flex items-center gap-2 text-xs text-blue-400">
                  <Loader2 className="size-4 animate-spin" />
                  <span>{t("Bezig met opslaan...")}</span>
                </div>
              ) : (
                <div className="space-y-1">
                  <Upload className="size-5 mx-auto text-zinc-400 group-hover:text-blue-400 transition-colors" />
                  <p className="text-xs font-medium text-zinc-300 group-hover:text-white">
                    {t("Contract toevoegen")}
                  </p>
                  <p className="text-[11px] text-zinc-500">
                    {t("Upload een PDF-contract of overeenkomst")}
                  </p>
                </div>
              )}
            </button>
          )}

          <input
            ref={fileInputRef}
            type="file"
            accept="application/pdf,.pdf"
            onChange={handleFileUpload}
            className="hidden"
          />
          {errors.contract && <p role="alert" className="text-xs font-medium text-rose-400">{errors.contract}</p>}
        </div>
      </div>
      <FormButtons
        busy={loading || uploadingContract}
        saveLabel={loading ? t("Bezig met opslaan...") : t("Save")}
        cancelLabel={t("Annuleer")}
        onCancel={onCancel}
      />
    </form>
  );
}
