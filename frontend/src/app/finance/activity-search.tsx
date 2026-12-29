"use client";

import { useEffect, useRef, useState, type FocusEvent, type KeyboardEvent, type ReactNode } from "react";
import { financeTransactionMethods } from "@backend/shared/finance";
import { t } from "@/lib/lang";
import { formatDateRange, formatDayMonthYear } from "./lib/finance-format";
import { emptySearch, isSearching, searchError, type FinanceSearch } from "./lib/finance-search";
import { Field, Notice, Select, cx, inputClass } from "./ui";

const surfaceField = "!bg-fin-surface";

type Option = "name" | "amount" | "date" | "method" | "direction" | "view";

interface ActivitySearchProps {
  value: FinanceSearch;
  onChange: (value: FinanceSearch) => void;
  /** Some loaded transactions have no payment type yet (imported before it was stored). */
  missingMethods: boolean;
  /** In/out filter, with the label of the chosen value ("" when not filtering). */
  direction: ReactNode;
  directionLabel: string;
  /** Sort and group selects. */
  view: ReactNode;
}

function amountLabel({ min, max }: FinanceSearch): string {
  if (min.trim() && max.trim()) return `€ ${min.trim()} – ${max.trim()}`;
  if (min.trim()) return t("finance.search.atLeast", { amount: min.trim() });
  return max.trim() ? t("finance.search.atMost", { amount: max.trim() }) : "";
}

function dateLabel({ from, to }: FinanceSearch): string {
  if (from && to && from <= to) return formatDateRange(from, to);
  if (from) return formatDayMonthYear(from);
  return to ? t("finance.search.until", { date: formatDayMonthYear(to) }) : "";
}

/** Every option is a chip; only the one in use is expanded, so the results stay on screen. */
export function ActivitySearch({ value, onChange, missingMethods, direction, directionLabel, view }: ActivitySearchProps) {
  const [option, setOption] = useState<Option | null>(null);
  const container = useRef<HTMLDivElement>(null);
  const set = (patch: Partial<FinanceSearch>) => onChange({ ...value, ...patch });
  const error = searchError(value);

  useEffect(() => {
    if (!option) return;
    const close = (event: PointerEvent) => {
      if (!container.current?.contains(event.target as Node)) setOption(null);
    };
    document.addEventListener("pointerdown", close);
    return () => document.removeEventListener("pointerdown", close);
  }, [option]);

  const onBlur = (event: FocusEvent) => {
    if (event.relatedTarget && !container.current?.contains(event.relatedTarget)) setOption(null);
  };
  const onKeyDown = (event: KeyboardEvent) => {
    if (event.key === "Escape" || (event.key === "Enter" && event.target instanceof HTMLInputElement)) setOption(null);
  };

  const chips: { id: Option; label: string; value: string }[] = [
    { id: "name", label: t("finance.search.chip.name"), value: value.name.trim() },
    { id: "amount", label: t("finance.search.chip.amount"), value: amountLabel(value) },
    { id: "date", label: t("finance.search.chip.date"), value: dateLabel(value) },
    { id: "method", label: t("finance.search.chip.method"), value: value.method && t(`finance.method.${value.method}`) },
    { id: "direction", label: t("finance.search.chip.direction"), value: directionLabel },
    { id: "view", label: t("finance.search.chip.view"), value: "" },
  ];

  return (
    <div
      ref={container}
      id="finance-search"
      role="search"
      aria-label={t("finance.search.open")}
      onBlur={onBlur}
      onKeyDown={onKeyDown}
      className="flex animate-fin-rise flex-col gap-2"
    >
      <div className="flex flex-wrap gap-2">
        {chips.map((chip) => (
          <button
            key={chip.id}
            type="button"
            aria-expanded={option === chip.id}
            aria-label={chip.value ? `${chip.label}: ${chip.value}` : undefined}
            onClick={() => setOption(option === chip.id ? null : chip.id)}
            className={cx(
              "fin-focus h-11 max-w-full min-w-11 cursor-pointer truncate rounded-full px-4 text-sm font-semibold",
              option === chip.id ? "bg-fin-raised text-fin-strong" : "bg-fin-surface",
              option !== chip.id && (chip.value ? "text-fin-accent" : "text-fin-subtle"),
            )}
          >
            {chip.value || chip.label}
          </button>
        ))}
        {isSearching(value) && (
          <button
            type="button"
            onClick={() => {
              onChange(emptySearch);
              setOption(null);
            }}
            className="fin-focus h-11 cursor-pointer rounded-full px-3 text-sm font-semibold text-fin-muted underline underline-offset-4"
          >
            {t("finance.search.clear")}
          </button>
        )}
      </div>

      {option === "name" && (
        <input
          type="search"
          autoFocus
          enterKeyHint="search"
          aria-label={t("finance.search.name")}
          className={cx(inputClass, surfaceField)}
          placeholder={t("finance.search.name")}
          value={value.name}
          onChange={(event) => set({ name: event.target.value })}
        />
      )}
      {option === "amount" && (
        <div className="grid grid-cols-2 gap-2">
          <Field label={t("finance.search.min")} autoFocus inputMode="decimal" placeholder="0,00" className={surfaceField} value={value.min} onChange={(event) => set({ min: event.target.value })} />
          <Field label={t("finance.search.max")} inputMode="decimal" placeholder="0,00" className={surfaceField} value={value.max} onChange={(event) => set({ max: event.target.value })} />
        </div>
      )}
      {option === "date" && (
        <div className="grid grid-cols-2 gap-2">
          <Field label={t("finance.search.from")} autoFocus type="date" className={surfaceField} value={value.from} onChange={(event) => set({ from: event.target.value })} />
          <Field label={t("finance.search.to")} type="date" className={surfaceField} value={value.to} onChange={(event) => set({ to: event.target.value })} />
        </div>
      )}
      {option === "method" && (
        <>
          <Select tone="surface" autoFocus aria-label={t("finance.search.method")} value={value.method} onChange={(event) => set({ method: event.target.value as FinanceSearch["method"] })}>
            <option value="">{t("finance.search.anyMethod")}</option>
            {financeTransactionMethods.map((method) => (
              <option key={method} value={method}>{t(`finance.method.${method}`)}</option>
            ))}
            <option value="unknown">{t("finance.method.unknown")}</option>
          </Select>
          {missingMethods && <Notice>{t("finance.search.missingMethods")}</Notice>}
        </>
      )}
      {option === "direction" && direction}
      {option === "view" && view}
      {error && <Notice error>{t(error)}</Notice>}
    </div>
  );
}
