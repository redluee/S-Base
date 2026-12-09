"use client";

import { useEffect, useState, type Ref } from "react";
import type { FinanceImportOrder, FinanceImportResult } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { formatCount } from "./lib/finance-format";
import { financeShapes } from "./shapes";
import { Action, Select, cx, fieldLabelClass } from "./ui";

/** Idle stage: dashed file drop target plus the collapsible method/privacy notes. */
export function ImportIdle({ inputRef, onFile }: { inputRef: Ref<HTMLInputElement>; onFile: (file: File | undefined) => void }) {
  return (
    <>
      <label className="relative flex h-24 cursor-pointer flex-col items-center justify-center gap-1 rounded-fin-group border-2 border-dashed border-fin-line text-fin-fg transition-colors focus-within:border-fin-accent hover:border-fin-muted">
        <input
          ref={inputRef}
          type="file"
          accept=".csv,.xml,text/csv,application/xml,text/xml"
          onChange={(event) => onFile(event.target.files?.[0])}
          className="absolute inset-0 size-full cursor-pointer opacity-0"
        />
        <span className="flex items-center gap-2.5 text-fin-body font-semibold">
          <svg viewBox="0 0 24 24" aria-hidden="true" className="size-[18px] fill-none stroke-fin-accent stroke-[2.5] [stroke-linecap:round] [stroke-linejoin:round]">
            <line x1="12" y1="16" x2="12" y2="4" />
            <polyline points="7,9 12,4 17,9" />
            <line x1="4" y1="20" x2="20" y2="20" />
          </svg>
          {t("finance.import.card.choose")}
        </span>
        <span className="text-xs text-fin-muted">{t("finance.import.card.limit")}</span>
      </label>
      <details className="group">
        <summary className="fin-focus flex min-h-11 cursor-pointer list-none items-center gap-2 rounded-fin-field text-sm font-semibold text-fin-subtle [&::-webkit-details-marker]:hidden">
          <svg viewBox="0 0 24 24" aria-hidden="true" className="size-4 fill-none stroke-current stroke-[2.5] transition-transform duration-460 ease-fin-pop group-open:rotate-180">
            <polyline points="6,9 12,15 18,9" />
          </svg>
          {t("finance.import.details")}
        </summary>
        <div className="flex flex-col gap-2 pt-1 text-fin-meta leading-relaxed text-fin-muted">
          <p>{t("finance.import.instructions")}</p>
          <p>{t("finance.import.privacy")}</p>
          <p>{t("finance.import.coverageHelp")}</p>
        </div>
      </details>
    </>
  );
}

/** CSV row order picker (ING CSV only); changing it re-runs the preview. */
export function ImportOrderSelect({
  order,
  disabled,
  onChange,
}: {
  order: FinanceImportOrder;
  disabled: boolean;
  onChange: (order: FinanceImportOrder) => void;
}) {
  return (
    <label className={fieldLabelClass}>
      {t("finance.import.sortOrder")}
      <Select
        value={order}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value === "ascending" ? "ascending" : "descending")}
      >
        <option value="descending">{t("finance.import.descending")}</option>
        <option value="ascending">{t("finance.import.ascending")}</option>
      </Select>
    </label>
  );
}

/** Done stage: check mark, summary and what changed. */
export function ImportDone({
  count,
  name,
  imported,
  onAnother,
}: {
  count: number;
  name: string;
  imported: FinanceImportResult;
  onAnother: () => void;
}) {
  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-3">
        <svg viewBox="0 0 24 24" aria-hidden="true" className="size-7 shrink-0 animate-fin-rise">
          <path d={financeShapes.circle} className="fill-fin-accent" />
          <polyline
            points="7,12 11,16 17,9"
            className="fill-none stroke-fin-accent-ink stroke-[2.6] [stroke-linecap:round] [stroke-linejoin:round]"
          />
        </svg>
        <span role="status" className="min-w-0 flex-1 text-sm text-fin-fg">
          {t("finance.import.card.done", { count: formatCount(count), name })}
        </span>
        <Action size="sm" variant="secondary" className="h-11" onClick={onAnother}>
          {t("finance.import.card.importAnother")}
        </Action>
      </div>
      <p className="text-fin-meta text-fin-muted">
        {t("finance.import.card.doneDetails", {
          created: formatCount(imported.createdAccounts),
          transactions: formatCount(imported.transactionsInserted),
          updated: formatCount(imported.updated),
          removed: formatCount(imported.transactionsRemoved),
        })}
      </p>
    </div>
  );
}

/** Progress bar for work without real progress: eases towards 90% and waits for the answer. */
export function ImportProgress({ label, slow }: { label: string; slow: boolean }) {
  const [started, setStarted] = useState(false);
  useEffect(() => {
    const frame = requestAnimationFrame(() => setStarted(true));
    return () => cancelAnimationFrame(frame);
  }, []);
  return (
    <div role="status" aria-busy="true" className="flex flex-col gap-2.5">
      <span className="text-sm text-fin-soft">{label}</span>
      <div aria-hidden="true" className="h-2.5 overflow-hidden rounded-full bg-fin-raised">
        <div
          className={cx(
            "h-full rounded-full bg-fin-accent transition-[width] ease-fin-out",
            slow ? "duration-[2400ms]" : "duration-[1400ms]",
            started ? "w-[90%]" : "w-0",
          )}
        />
      </div>
    </div>
  );
}
