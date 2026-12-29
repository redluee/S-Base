"use client";

import { useEffect, useRef, useState, type FocusEvent, type KeyboardEvent, type ReactNode } from "react";
import { financeTransactionMethods } from "@backend/shared/finance";
import { ArrowDownWideNarrow, ArrowLeftRight, Calendar, CreditCard, Euro, RotateCcw, type LucideIcon } from "lucide-react";
import { t } from "@/lib/lang";
import { formatDateRange, formatDayMonthYear } from "./lib/finance-format";
import { emptySearch, isSearching, searchError, type FinanceSearch } from "./lib/finance-search";
import { Field, Notice, RoundButton, Select, cx, inputClass } from "./ui";

const surfaceField = "!bg-fin-surface";

type Option = "amount" | "date" | "method" | "direction" | "view";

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

/** The name field is always there and takes focus on open; the other options are icon buttons that expand one at a time. */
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
    if (event.key !== "Escape" && !(event.key === "Enter" && event.target instanceof HTMLInputElement)) return;
    (event.target as HTMLElement).blur();
    setOption(null);
  };

  const filters: { id: Option; icon: LucideIcon; label: string; value: string }[] = [
    { id: "amount", icon: Euro, label: t("finance.search.chip.amount"), value: amountLabel(value) },
    { id: "date", icon: Calendar, label: t("finance.search.chip.date"), value: dateLabel(value) },
    { id: "method", icon: CreditCard, label: t("finance.search.chip.method"), value: value.method && t(`finance.method.${value.method}`) },
    { id: "direction", icon: ArrowLeftRight, label: t("finance.search.chip.direction"), value: directionLabel },
    { id: "view", icon: ArrowDownWideNarrow, label: t("finance.search.chip.view"), value: "" },
  ];
  const chosen = filters.map((filter) => filter.value).filter(Boolean).join(" · ");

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
      <input
        type="search"
        autoFocus
        enterKeyHint="search"
        aria-label={t("finance.search.name")}
        className={cx(inputClass, surfaceField)}
        placeholder={t("finance.search.name")}
        value={value.name}
        onFocus={() => setOption(null)}
        onChange={(event) => set({ name: event.target.value })}
      />
      <div className="flex gap-2">
        {filters.map(({ id, icon: Icon, label, value: current }) => (
          <RoundButton
            key={id}
            size="sm"
            label={current ? `${label}: ${current}` : label}
            title={label}
            aria-expanded={option === id}
            onClick={() => setOption(option === id ? null : id)}
            className={cx(option === id && "!bg-fin-raised", current && "!text-fin-accent")}
          >
            <Icon className="size-5" aria-hidden="true" />
          </RoundButton>
        ))}
        {isSearching(value) && (
          <RoundButton
            size="sm"
            label={t("finance.search.clear")}
            title={t("finance.search.clear")}
            className="ml-auto"
            onClick={() => {
              onChange(emptySearch);
              setOption(null);
            }}
          >
            <RotateCcw className="size-5" aria-hidden="true" />
          </RoundButton>
        )}
      </div>
      {chosen && <p className="px-1 text-fin-meta font-semibold text-fin-accent">{chosen}</p>}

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
