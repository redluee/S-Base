"use client";

import { Download, ExternalLink } from "lucide-react";
import { useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "./form-window";
import { PdfView } from "./pdf-view";
import { FOCUS } from "./styles";

const ACTION = cn(
  "flex size-11 items-center justify-center rounded-lg text-muted-foreground transition-colors hover:text-foreground",
  FOCUS,
);

export const isPdf = (path: string) => path.toLowerCase().endsWith(".pdf");

/** Shows an uploaded contract or receipt. */
export function DocumentWindow({ title, path, fileName, onClose }: {
  title: string;
  path: string;
  fileName: string;
  onClose: () => void;
}) {
  const [unreadable, setUnreadable] = useState(false);
  return (
    <InfoWindow
      wide
      title={title}
      subtitle={fileName}
      onClose={onClose}
      actions={
        <>
          <a href={path} download={fileName} aria-label={t("Downloaden")} title={t("Downloaden")} className={ACTION}>
            <Download className="size-5" aria-hidden="true" />
          </a>
          <a
            href={path}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={t("Openen in nieuw tabblad")}
            title={t("Openen in nieuw tabblad")}
            className={ACTION}
          >
            <ExternalLink className="size-5" aria-hidden="true" />
          </a>
        </>
      }
    >
      {isPdf(path) ? (
        <PdfView source={path} label={fileName} />
      ) : unreadable ? (
        <p className="py-16 text-center text-sm text-muted-foreground">{t("cashflow.documentUnreadable")}</p>
      ) : (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={path} alt={fileName} onError={() => setUnreadable(true)} className="mx-auto max-w-full rounded-md" />
      )}
    </InfoWindow>
  );
}
