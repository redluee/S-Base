"use client";

import { FileText, Upload, X } from "lucide-react";
import { useId, useRef, useState } from "react";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { cn } from "@/lib/utils";
import { useReportWrong } from "./disclosure";
import { FOCUS, TEXT_BUTTON } from "./styles";

export interface UploadedFile {
  path: string;
  name: string;
}

const KINDS = {
  pdf: { accept: "application/pdf,.pdf", hint: "cashflow.pdfHint" },
  receipt: { accept: "application/pdf,image/*,.pdf,.png,.jpg,.jpeg", hint: "cashflow.receiptHint" },
};

const isPdfFile = (file: File) => file.type === "application/pdf" || file.name.toLowerCase().endsWith(".pdf");

/** One file that belongs to a record, such as a contract or a receipt. */
export function UploadField({ label, hideLabel = false, kind, file, onChange, onBusy }: {
  label: string;
  /** For a folded section that already says it. */
  hideLabel?: boolean;
  kind: keyof typeof KINDS;
  file: UploadedFile | null;
  onChange: (file: UploadedFile | null) => void;
  /** So the form is not saved while the file is still on its way. */
  onBusy: (busy: boolean) => void;
}) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);
  const [refused, setRefused] = useState(false);
  const action = useActionError();
  const error = refused ? t("Alleen PDF-bestanden zijn toegestaan.") : action.error;
  useReportWrong(id, Boolean(error));

  async function upload(chosen: File) {
    action.clear();
    const wrongType = kind === "pdf" && !isPdfFile(chosen);
    setRefused(wrongType);
    if (wrongType) return;
    setUploading(true);
    onBusy(true);
    try {
      const saved = await api.cashflow.upload(chosen, chosen.name);
      onChange({ path: saved.filePath, name: chosen.name || saved.originalName });
    } catch (err) {
      action.report(err, "Bestand uploaden mislukt");
    } finally {
      setUploading(false);
      onBusy(false);
    }
  }

  return (
    <div role="group" aria-labelledby={id} className="space-y-1.5">
      <p id={id} className={cn("text-fin-meta font-medium text-fin-muted", hideLabel && "sr-only")}>
        {label} <span className="font-normal">({t("optioneel")})</span>
      </p>
      {file && !uploading ? (
        <div className="flex flex-wrap items-center gap-x-1 rounded-fin-field bg-fin-raised px-0.5 in-[[role=dialog]_[data-section]]:bg-fin-line py-0.5">
          <a href={file.path} target="_blank" rel="noopener noreferrer" className={cn(TEXT_BUTTON, "min-w-0 flex-1 text-foreground")}>
            <FileText className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
            <span className="wrap-anywhere">{file.name}</span>
          </a>
          <button type="button" onClick={() => input.current?.click()} className={TEXT_BUTTON}>
            {t("cashflow.replaceFile")}
          </button>
          <button
            type="button"
            onClick={() => onChange(null)}
            aria-label={t("cashflow.removeFile", { name: file.name })}
            className={cn(TEXT_BUTTON, "min-w-9 justify-center max-sm:min-w-11 pointer-coarse:min-w-11")}
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        </div>
      ) : (
        <button
          type="button"
          disabled={uploading}
          onClick={() => input.current?.click()}
          className={cn(
            "flex min-h-14 w-full cursor-pointer items-center gap-3 rounded-fin-field border-2 border-dashed border-fin-line px-3.5 py-2 text-left transition-colors hover:bg-fin-raised disabled:cursor-wait",
            FOCUS,
          )}
        >
          <Upload className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
          <span className="min-w-0">
            <span className="block text-sm font-medium text-foreground" aria-live="polite">
              {t(uploading ? "cashflow.uploading" : "cashflow.chooseFile")}
            </span>
            <span className="block text-fin-meta text-fin-muted">{t(KINDS[kind].hint)}</span>
          </span>
        </button>
      )}
      {error && (
        <p role="alert" className="text-fin-meta font-medium text-fin-danger">
          {error}
        </p>
      )}
      <input
        ref={input}
        type="file"
        accept={KINDS[kind].accept}
        className="hidden"
        tabIndex={-1}
        aria-hidden="true"
        onChange={(event) => {
          const chosen = event.target.files?.[0];
          event.target.value = "";
          if (chosen) void upload(chosen);
        }}
      />
    </div>
  );
}
