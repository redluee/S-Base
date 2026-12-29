"use client";

import { SlidersHorizontal, X } from "lucide-react";
import { type ReactNode, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "./form-window";
import { SearchField } from "./search-field";
import { FOCUS, PRIMARY_BUTTON, ROUND_BUTTON, SECONDARY_BUTTON } from "./styles";

/** Below this a list is read faster than it is searched. */
const WORTH_SEARCHING = 8;

const RESULT = "px-1 text-fin-meta font-medium text-fin-muted tabular-nums";

/**
 * Finding something in a list: a search field and one round button. That button opens a sheet with every filter and the
 * order of the list. What is set shows as a chip under the field, and a press on a chip takes it away.
 */
export function ListToolbar({ query, onQuery, searchLabel, count, chips = [], onClear, result, children }: {
  query: string;
  onQuery: (query: string) => void;
  searchLabel: string;
  /** How many records there are without a filter; a short list gets no search field. */
  count: number;
  chips?: ({ label: string; onRemove: () => void } | false | null | undefined)[];
  onClear: () => void;
  /** What the list shows now, such as "4 facturen · € 1.200,00". Read out when it changes. */
  result: string;
  /** The filters, each a `Field` or `ChoiceChips`. Without them there is no button. */
  children?: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const filterButton = useRef<HTMLButtonElement>(null);
  const showButton = useRef<HTMLButtonElement>(null);
  const active = chips.filter((chip) => chip !== false && chip != null);
  const searchable = count >= WORTH_SEARCHING || query !== "";
  if (!searchable && !children) return null;
  const status = (className: string) => (
    <p role="status" className={className}>
      {result}
    </p>
  );
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-end gap-2">
        {!searchable && status(cn(RESULT, "min-w-0 flex-1"))}
        {searchable && <SearchField value={query} onChange={onQuery} label={searchLabel} className="min-w-0 flex-1" />}
        {children && (
          <button
            ref={filterButton}
            type="button"
            aria-label={active.length > 0 ? t("cashflow.filtersActive", { count: String(active.length) }) : t("cashflow.filterAndSort")}
            onClick={() => setOpen(true)}
            className={ROUND_BUTTON}
          >
            <SlidersHorizontal className="size-[18px]" aria-hidden="true" />
            {active.length > 0 && (
              <span aria-hidden="true" className="absolute top-2 right-2 size-2.5 rounded-full border-2 border-fin-surface bg-fin-accent" />
            )}
          </button>
        )}
      </div>
      {active.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {active.map((chip, index) => (
            <button
              key={`${index}-${chip.label}`}
              type="button"
              aria-label={t("cashflow.removeFilter", { name: chip.label })}
              onClick={() => {
                chip.onRemove();
                filterButton.current?.focus();
              }}
              className={cn(
                "flex min-h-11 max-w-full cursor-pointer items-center gap-2 rounded-full bg-fin-raised pr-3 pl-4 text-sm font-semibold text-fin-fg transition-colors hover:bg-fin-line",
                FOCUS,
              )}
            >
              <span className="truncate">{chip.label}</span>
              <X className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
            </button>
          ))}
        </div>
      )}
      {searchable && status(active.length > 0 || query ? cn(RESULT, "-mb-1") : "sr-only")}
      {open && (
        <InfoWindow
          title={t("cashflow.filterAndSort")}
          onClose={() => setOpen(false)}
          footer={
            <>
              {active.length > 0 && (
                <Button
                  variant="outline"
                  onClick={() => {
                    onClear();
                    showButton.current?.focus();
                  }}
                  className={SECONDARY_BUTTON}
                >
                  {t("Wis filters")}
                </Button>
              )}
              <Button ref={showButton} onClick={() => setOpen(false)} className={cn(PRIMARY_BUTTON, "min-w-0 flex-1")}>
                <span className="truncate">{t("cashflow.showResult", { result })}</span>
              </Button>
            </>
          }
        >
          <div className="flex flex-col gap-5">{children}</div>
        </InfoWindow>
      )}
    </div>
  );
}

/** One choice out of a few, all in view. */
export function ChoiceChips({ label, value, options, onChange }: {
  label: string;
  value: string;
  options: { value: string; label: string; count?: number }[];
  onChange: (value: string) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-col gap-2">
      <p className="text-fin-meta font-medium text-fin-muted">{label}</p>
      <div className="flex flex-wrap gap-2">
        {options.map((option) => {
          const active = option.value === value;
          return (
            <button
              key={option.value}
              type="button"
              aria-pressed={active}
              onClick={() => onChange(option.value)}
              className={cn(
                "flex min-h-11 cursor-pointer items-center gap-2 rounded-full px-4 text-sm font-semibold transition-colors",
                FOCUS,
                active ? "bg-fin-fg text-fin-bg" : "bg-fin-raised text-fin-fg hover:bg-fin-line",
              )}
            >
              {option.label}
              {option.count !== undefined && (
                <span className={cn("font-medium tabular-nums", active ? "text-fin-bg/70" : "text-fin-muted")}>{option.count}</span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
