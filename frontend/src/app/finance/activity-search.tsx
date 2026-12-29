"use client";

import { financeTransactionMethods } from "@backend/shared/finance";
import { t } from "@/lib/lang";
import { emptySearch, isSearching, searchError, type FinanceSearch } from "./lib/finance-search";
import { Action, Field, Notice, Select, cx, fieldLabelClass, inputClass } from "./ui";

const surfaceField = "!bg-fin-surface";

interface ActivitySearchProps {
  value: FinanceSearch;
  onChange: (value: FinanceSearch) => void;
  /** Some loaded transactions have no payment type yet (imported before it was stored). */
  missingMethods: boolean;
}

export function ActivitySearch({ value, onChange, missingMethods }: ActivitySearchProps) {
  const set = (patch: Partial<FinanceSearch>) => onChange({ ...value, ...patch });
  const error = searchError(value);
  return (
    <div id="finance-search" role="search" aria-label={t("finance.search.open")} className="flex animate-fin-rise flex-col gap-2">
      <label className={fieldLabelClass}>
        {t("finance.search.name")}
        <input
          type="search"
          autoFocus
          className={cx(inputClass, surfaceField)}
          placeholder={t("finance.search.namePlaceholder")}
          value={value.name}
          onChange={(event) => set({ name: event.target.value })}
        />
      </label>
      <div className="grid grid-cols-2 gap-2">
        <Field label={t("finance.search.min")} inputMode="decimal" placeholder="0,00" className={surfaceField} value={value.min} onChange={(event) => set({ min: event.target.value })} />
        <Field label={t("finance.search.max")} inputMode="decimal" placeholder="0,00" className={surfaceField} value={value.max} onChange={(event) => set({ max: event.target.value })} />
        <Field label={t("finance.search.from")} type="date" className={surfaceField} value={value.from} onChange={(event) => set({ from: event.target.value })} />
        <Field label={t("finance.search.to")} type="date" className={surfaceField} value={value.to} onChange={(event) => set({ to: event.target.value })} />
      </div>
      <label className={fieldLabelClass}>
        {t("finance.search.method")}
        <Select tone="surface" value={value.method} onChange={(event) => set({ method: event.target.value as FinanceSearch["method"] })}>
          <option value="">{t("finance.search.anyMethod")}</option>
          {financeTransactionMethods.map((method) => (
            <option key={method} value={method}>{t(`finance.method.${method}`)}</option>
          ))}
          <option value="unknown">{t("finance.method.unknown")}</option>
        </Select>
      </label>
      {error && <Notice error>{t(error)}</Notice>}
      {value.method && missingMethods && <Notice>{t("finance.search.missingMethods")}</Notice>}
      {isSearching(value) && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p role="status" className="px-1 text-fin-meta text-fin-muted">{t("finance.search.allHistory")}</p>
          <Action variant="secondary" size="sm" onClick={() => onChange(emptySearch)}>{t("finance.search.clear")}</Action>
        </div>
      )}
    </div>
  );
}
