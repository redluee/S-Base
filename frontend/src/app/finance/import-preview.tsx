"use client";

import type { ReactNode } from "react";
import type { FinanceData, FinanceImportPreview, FinanceImportSource } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { formatCount, formatNumericDate } from "./lib/finance-format";
import type { ImportChoice, ImportReview } from "./lib/finance-import";
import { ImportHint, ImportSource } from "./import-source";
import { Action, fieldLabelClass, inputClass } from "./ui";

/** Preview stage: file summary, per-source mapping or anchor balance, review hints and the import action. */
export function ImportPreview({
  fileName,
  preview,
  review,
  data,
  choices,
  anchors,
  orderSelect,
  busy,
  error,
  onChoice,
  onAnchor,
  onRecheck,
  onCancel,
  onSave,
}: {
  fileName: string;
  preview: FinanceImportPreview;
  review: ImportReview;
  data: FinanceData;
  choices: Record<string, ImportChoice>;
  anchors: Record<string, string>;
  orderSelect: ReactNode;
  busy: boolean;
  error: string;
  onChoice: (sourceKey: string, choice: ImportChoice) => void;
  onAnchor: (sourceKey: string, value: string) => void;
  onRecheck: () => void;
  onCancel: () => void;
  onSave: () => void;
}) {
  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-col gap-0.5">
        <div className="flex items-baseline justify-between gap-3">
          <span className="min-w-0 truncate text-fin-body font-semibold text-fin-fg">{fileName}</span>
          <span className="shrink-0 text-sm text-fin-muted">
            {t("finance.import.card.summary", {
              rows: formatCount(preview.rowCount),
              accounts: formatCount(preview.sources.length),
            })}
          </span>
        </div>
        <span className="text-fin-meta text-fin-muted">
          {t("finance.import.detected", { format: t(`finance.import.format.${preview.format}`) })}
        </span>
      </div>
      {orderSelect}
      {review.skipped > 0 && (
        <ImportHint>
          {t("finance.import.previewSummary", {
            accounts: formatCount(preview.sources.length),
            rows: formatCount(preview.rowCount),
            skipped: formatCount(review.skipped),
          })}
        </ImportHint>
      )}
      {preview.sources.map((source) =>
        source.needsBalance ? (
          <AnchorSource
            key={source.sourceKey}
            source={source}
            value={anchors[source.sourceKey] ?? ""}
            busy={busy}
            onChange={(value) => onAnchor(source.sourceKey, value)}
            onRecheck={onRecheck}
          />
        ) : (
          <ImportSource
            key={source.sourceKey}
            source={source}
            data={data}
            choice={choices[source.sourceKey]}
            busy={busy}
            onChange={(choice) => onChoice(source.sourceKey, choice)}
          />
        ),
      )}
      {review.duplicates && <ImportHint error>{t("finance.import.duplicateTarget")}</ImportHint>}
      {review.missingConsent && <ImportHint>{t("finance.import.consentRequired")}</ImportHint>}
      <p className="text-fin-meta leading-relaxed text-fin-muted">{t("finance.import.reviewHelp")}</p>
      {error && <ImportHint error>{error}</ImportHint>}
      <div className="flex gap-2">
        <Action variant="secondary" onClick={onCancel}>
          {t("finance.import.card.cancel")}
        </Action>
        <Action
          className="min-w-0 flex-1"
          disabled={busy || !review.selectedCount || review.missingConsent || review.duplicates}
          onClick={onSave}
        >
          <span className="truncate">{t("finance.import.save", { count: formatCount(review.selectedCount) })}</span>
        </Action>
      </div>
    </div>
  );
}

/** A source without balances: asks for the closing balance so the backend can reconstruct the day balances. */
function AnchorSource({
  source,
  value,
  busy,
  onChange,
  onRecheck,
}: {
  source: FinanceImportSource;
  value: string;
  busy: boolean;
  onChange: (value: string) => void;
  onRecheck: () => void;
}) {
  const date = formatNumericDate(source.lastDate ?? null);
  return (
    <section className="flex flex-col gap-3 border-t border-fin-divider pt-4">
      <h4 className="text-fin-body font-semibold text-fin-fg">
        {source.suggestedName || t("finance.import.sourceAccount", { suffix: source.label })}
      </h4>
      <ImportHint>{t("finance.import.anchorHelp", { date, rows: formatCount(source.rowCount) })}</ImportHint>
      <label className={fieldLabelClass}>
        {t("finance.import.anchorLabel", { date })}
        <input
          className={inputClass}
          inputMode="decimal"
          value={value}
          disabled={busy}
          onChange={(event) => onChange(event.target.value)}
        />
      </label>
      <Action size="sm" variant="secondary" className="self-start" disabled={busy || !value.trim()} onClick={onRecheck}>
        {t("finance.import.recheck")}
      </Action>
    </section>
  );
}
