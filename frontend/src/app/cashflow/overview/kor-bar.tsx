"use client";

import { KOR_LIMIT } from "@backend/shared/cashflow";
import { ChevronRight, FileText } from "lucide-react";
import { useState } from "react";
import type { CashflowKorStatus } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Attention } from "../attention";
import { formatEuro } from "../cashflow-format";
import { korNotice } from "../kor-text";
import { RecordWindow } from "../record-window";
import { FOCUS } from "../styles";

/** One line while the limit of the KOR is near, in red once it is passed. What that means is behind it. */
export function KorBar({ kor }: { kor: CashflowKorStatus }) {
  const [open, setOpen] = useState(false);
  const notice = korNotice(kor);
  if (!notice) return null;
  const { level, year, turnover, crossedBy } = notice;
  const isOver = level === "over";
  const distance = formatEuro(notice.distance);
  const text = t(isOver ? "cashflow.kor.over" : "cashflow.kor.near", { amount: distance });
  return (
    <>
      {isOver ? (
        <Attention onOpen={() => setOpen(true)}>{text}</Attention>
      ) : (
        <button
          type="button"
          onClick={() => setOpen(true)}
          className={cn(
            "flex min-h-12 w-full cursor-pointer items-center gap-3 rounded-fin-tile bg-fin-surface px-4 py-2.5 text-left text-sm font-medium text-fin-fg transition-colors hover:bg-fin-raised",
            FOCUS,
          )}
        >
          <span className="min-w-0 flex-1 wrap-anywhere">{text}</span>
          <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
        </button>
      )}
      {open && (
        <RecordWindow
          title={t("cashflow.kor.title", { year: String(year) })}
          onClose={() => setOpen(false)}
          facts={[
            { label: t("cashflow.kor.turnover"), value: formatEuro(turnover) },
            { label: t("cashflow.kor.limit"), value: formatEuro(KOR_LIMIT) },
            { label: t(isOver ? "cashflow.kor.above" : "cashflow.kor.left"), value: distance, danger: isOver },
          ]}
          actions={[
            crossedBy
              ? { icon: FileText, label: t("cashflow.kor.crossedBy", { number: crossedBy.invoiceNumber }), href: `/cashflow/invoices/${crossedBy.id}` }
              : { icon: FileText, label: t("cashflow.kor.invoices", { year: String(year) }), href: `/cashflow/invoices?year=${year}` },
          ]}
        >
          <div className="space-y-2 px-1 text-fin-body text-pretty text-fin-subtle">
            <p>{t(isOver ? "cashflow.kor.whatOver" : "cashflow.kor.whatNear")}</p>
            <p className="text-fin-meta text-fin-muted">{t("cashflow.kor.counts")}</p>
          </div>
        </RecordWindow>
      )}
    </>
  );
}
