"use client";

import { Download, ExternalLink, FileText, X } from "lucide-react";
import { IconAction } from "@/app/cashflow/icon-action";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";

const ACTION =
  "inline-flex min-h-11 min-w-11 items-center justify-center gap-1.5 rounded-lg bg-zinc-800 px-3 py-1.5 text-xs font-medium text-zinc-200 transition-colors hover:bg-zinc-700";

/** Shows an uploaded contract or receipt: a PDF in a frame, a photo as an image. */
export function DocumentModal({ title, path, fileName, onClose }: {
  title: string;
  path: string;
  fileName: string;
  onClose: () => void;
}) {
  return (
    <ModalOverlay open onClose={onClose} label={title} className="p-3 sm:p-6" backdropClassName="bg-black/80" popupClassName="w-full max-w-4xl">
      <div className="relative flex max-h-[92vh] w-full flex-col overflow-hidden rounded-2xl border border-zinc-800 bg-zinc-900 shadow-2xl">
        <div className="flex items-center justify-between border-b border-zinc-800 bg-zinc-900/90 px-5 py-3.5">
          <div className="flex min-w-0 items-center gap-3">
            <div className="shrink-0 rounded-xl border border-blue-500/20 bg-blue-500/10 p-2 text-blue-400">
              <FileText className="size-5" />
            </div>
            <div className="min-w-0">
              <h2 className="truncate text-base font-semibold text-white">{title}</h2>
              <p className="truncate text-xs text-zinc-400">{fileName}</p>
            </div>
          </div>
          <div className="flex shrink-0 items-center gap-2">
            <a href={path} aria-label={t("Downloaden")} download={fileName} className={ACTION}>
              <Download className="size-3.5" />
              <span className="hidden sm:inline">{t("Downloaden")}</span>
            </a>
            <a href={path} aria-label={t("Openen in nieuw tabblad")} target="_blank" rel="noopener noreferrer" className={ACTION}>
              <ExternalLink className="size-3.5" />
              <span className="hidden sm:inline">{t("Openen in nieuw tabblad")}</span>
            </a>
            <IconAction icon={X} label={t("Sluiten")} onClick={onClose} />
          </div>
        </div>

        <div className="relative flex min-h-[60vh] flex-1 items-center justify-center overflow-auto bg-zinc-950 p-2 sm:min-h-[72vh] sm:p-4">
          {path.toLowerCase().endsWith(".pdf") ? (
            <iframe
              src={path}
              title={fileName}
              className="h-full min-h-[58vh] w-full rounded-xl border border-zinc-800 bg-zinc-900 sm:min-h-[70vh]"
            />
          ) : (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={path} alt={fileName} className="max-h-[70vh] max-w-full rounded-xl border border-zinc-800 object-contain" />
          )}
        </div>
      </div>
    </ModalOverlay>
  );
}
