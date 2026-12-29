"use client";

import { useState, type ReactNode } from "react";
import { ChevronDown } from "lucide-react";
import type { FinanceData, FinanceImportSource } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { formatCount, formatMoney, formatNumericDate } from "./lib/finance-format";
import { defaultImportChoice, importRows, type ImportChoice } from "./lib/finance-import";
import { Action, Select, cx, fieldLabelClass, inputClass } from "./ui";

/** Quiet note inside the import card (inset tone; coral for errors). */
export function ImportHint({ children, error = false }: { children: ReactNode; error?: boolean }) {
  return (
    <p
      role={error ? "alert" : undefined}
      className={cx(
        "rounded-fin-field px-3.5 py-3 text-fin-meta leading-relaxed",
        error ? "bg-fin-danger-bg text-fin-danger-fg" : "bg-fin-inset text-fin-soft",
      )}
    >
      {children}
    </p>
  );
}

const checkbox = "fin-focus size-5 shrink-0 cursor-pointer accent-fin-accent";

/** One bank account found in the file: destination, new-account fields, opening consent and day selection. */
export function ImportSource({
  source,
  data,
  choice,
  busy,
  onChange,
}: {
  source: FinanceImportSource;
  data: FinanceData;
  choice: ImportChoice;
  busy: boolean;
  onChange: (choice: ImportChoice) => void;
}) {
  const [showDates, setShowDates] = useState(false);
  const rows = importRows(source, data, choice.target);
  const account = data.accounts.find((entry) => entry.id === Number(choice.target));
  const earlier = account && rows.some((row) => choice.dates.includes(row.date) && row.date < account.openingDate);
  const lastImported = rows.at(-1);
  const laterBalance = lastImported
    ? data.observations
      .filter((entry) => entry.accountId === account?.id && entry.date > lastImported.date)
      .sort((a, b) => b.date.localeCompare(a.date))[0]
    : undefined;
  const conflicts = rows.filter((row) => row.state === "conflict").length;
  const title = source.suggestedName
    ? `${source.suggestedName} · ${source.label}`
    : t("finance.import.sourceAccount", { suffix: source.label });
  const changeTarget = (target: string) =>
    onChange({
      ...defaultImportChoice(source, data, target),
      name: choice.name || source.suggestedName || t("finance.import.defaultName", { suffix: source.label }),
    });

  return (
    <section aria-label={title} className="flex flex-col gap-3 border-t border-fin-divider pt-4">
      <header className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <div className="flex min-w-0 flex-col gap-0.5">
          <h4 className="truncate text-fin-body font-semibold text-fin-fg">{title}</h4>
          <p className="text-fin-meta text-fin-muted">
            {[
              source.bank,
              rows.length
                ? t("finance.import.sourceSummary", {
                  rows: formatCount(source.rowCount),
                  days: formatCount(rows.length),
                  start: formatNumericDate(rows[0].date),
                  end: formatNumericDate(rows[rows.length - 1].date),
                })
                : null,
            ]
              .filter(Boolean)
              .join(" · ")}
          </p>
        </div>
        {lastImported && (
          <div className="flex flex-col items-end gap-0.5">
            <span className="fin-eyebrow-sm text-fin-muted">{formatNumericDate(lastImported.date)}</span>
            <span className="fin-num text-fin-stat text-fin-strong">{formatMoney(lastImported.balanceCents)}</span>
          </div>
        )}
      </header>
      {laterBalance && (
        <ImportHint>
          {t("finance.import.laterBalance", { date: formatNumericDate(laterBalance.date), amount: formatMoney(laterBalance.balanceCents) })}
        </ImportHint>
      )}
      {!!source.reconstructedRowCount && (
        <ImportHint>{t("finance.import.reconstructed", { count: formatCount(source.reconstructedRowCount) })}</ImportHint>
      )}
      <label className={fieldLabelClass}>
        {t("finance.import.destination")}
        <Select value={choice.target} disabled={busy} onChange={(event) => changeTarget(event.target.value)}>
          <option value="">{t("finance.import.skipAccount")}</option>
          <option value="new">{t("finance.import.createAccount")}</option>
          {data.accounts.map((entry) => (
            <option key={entry.id} value={entry.id}>
              {entry.name}
              {entry.archived ? ` · ${t("finance.archived")}` : ""}
            </option>
          ))}
        </Select>
      </label>
      {choice.target === "new" && (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          <label className={fieldLabelClass}>
            {t("finance.accountName")}
            <input
              className={inputClass}
              required
              maxLength={120}
              value={choice.name}
              disabled={busy}
              onChange={(event) => onChange({ ...choice, name: event.target.value })}
            />
          </label>
          <label className={fieldLabelClass}>
            {t("finance.accountType")}
            <Select
              value={choice.type}
              disabled={busy}
              onChange={(event) => onChange({ ...choice, type: event.target.value === "savings" ? "savings" : "current" })}
            >
              <option value="current">{t("finance.current")}</option>
              <option value="savings">{t("finance.savings")}</option>
            </Select>
          </label>
        </div>
      )}
      {account?.archived && <ImportHint>{t("finance.import.archivedHelp")}</ImportHint>}
      {choice.target && (
        <>
          {earlier && (
            <label className="flex min-h-11 cursor-pointer items-start gap-3 rounded-fin-field bg-fin-inset px-3.5 py-3 text-fin-meta leading-relaxed text-fin-soft">
              <input
                type="checkbox"
                className={cx(checkbox, "mt-px")}
                disabled={busy}
                checked={choice.extendOpening}
                onChange={(event) => onChange({ ...choice, extendOpening: event.target.checked })}
              />
              <span>{t("finance.import.extendOpening", { date: formatNumericDate(account.openingDate) })}</span>
            </label>
          )}
          {conflicts > 0 && <ImportHint>{t("finance.import.conflictHelp")}</ImportHint>}
          <button
            type="button"
            aria-expanded={showDates}
            onClick={() => setShowDates(!showDates)}
            className="fin-focus flex min-h-11 w-full cursor-pointer items-center justify-between gap-3 rounded-fin-field text-left text-sm font-semibold text-fin-fg"
          >
            <span className="flex flex-col gap-0.5">
              <span>{t("finance.import.card.showDates", { selected: formatCount(choice.dates.length), total: formatCount(rows.length) })}</span>
              <span className="text-fin-meta font-medium text-fin-muted">
                {t("finance.import.selectionSummary", {
                  selected: formatCount(choice.dates.length),
                  same: formatCount(rows.filter((row) => row.state === "same").length),
                  conflicts: formatCount(conflicts),
                })}
              </span>
            </span>
            <ChevronDown
              aria-hidden="true"
              strokeWidth={2.5}
              className={cx("size-[18px] shrink-0 text-fin-muted transition-transform duration-460 ease-fin-pop", showDates && "rotate-180")}
            />
          </button>
          {showDates && (
            <div className="flex animate-fin-rise flex-col gap-3">
              <div className="flex flex-wrap gap-2">
                <Action
                  size="sm"
                  variant="secondary"
                  disabled={busy}
                  onClick={() => onChange({ ...choice, dates: rows.filter((row) => row.state !== "conflict").map((row) => row.date) })}
                >
                  {t("finance.import.selectSafe")}
                </Action>
                <Action size="sm" variant="ghost" disabled={busy} onClick={() => onChange({ ...choice, dates: [] })}>
                  {t("finance.import.selectNone")}
                </Action>
              </div>
              <fieldset
                disabled={busy}
                aria-label={t("finance.import.dates")}
                className="flex max-h-80 flex-col gap-0.5 overflow-y-auto overscroll-contain rounded-fin-field"
              >
                {rows.map((row) => (
                  <label
                    key={row.date}
                    className={cx(
                      "flex min-h-11 cursor-pointer items-center gap-3 bg-fin-inset px-3.5 py-2.5",
                      row.state === "same" ? "text-fin-muted" : "text-fin-soft",
                    )}
                  >
                    <input
                      type="checkbox"
                      className={checkbox}
                      checked={choice.dates.includes(row.date)}
                      onChange={(event) =>
                        onChange({
                          ...choice,
                          dates: event.target.checked
                            ? [...choice.dates, row.date]
                            : choice.dates.filter((date) => date !== row.date),
                        })
                      }
                    />
                    <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                      <span className="flex flex-wrap justify-between gap-2 text-fin-meta">
                        <span>{formatNumericDate(row.date)}</span>
                        <span className="fin-num text-fin-fg">{formatMoney(row.balanceCents)}</span>
                      </span>
                      <span className={cx("text-xs", row.state === "conflict" ? "text-fin-danger" : "text-fin-muted")}>
                        {row.state === "conflict"
                          ? t("finance.import.replace", { amount: formatMoney(row.expectedCents) })
                          : t(`finance.import.row.${row.state}`)}
                      </span>
                    </span>
                  </label>
                ))}
              </fieldset>
            </div>
          )}
        </>
      )}
    </section>
  );
}
