"use client";

import { SlidersHorizontal, X } from "lucide-react";
import { useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { type FilterChoice, FilterField, FilterPill } from "./filter-select";
import { InfoWindow } from "./form-window";
import { SearchField } from "./search-field";
import { FOCUS, PRESS, PRIMARY_BUTTON, ROUND_BUTTON, SECONDARY_BUTTON, TEXT_BUTTON } from "./styles";

/** Below this a list is read faster than it is searched. */
const WORTH_SEARCHING = 8;

/**
 * Finding something in a list. On a desktop every filter is a pill next to the search field. On a phone they are behind
 * one round button, in a sheet; what is set there shows as a chip under the field, and a press on a chip takes it away.
 */
export function ListToolbar({ query, onQuery, searchLabel, count, choices = [], sort, onClear, result, isResultShown = true }: {
  query: string;
  onQuery: (query: string) => void;
  searchLabel: string;
  /** How many records there are without a filter; a short list gets no search field. */
  count: number;
  choices?: (FilterChoice | false)[];
  /** For a list whose order matters most: always in view, also on a phone. */
  sort?: FilterChoice | false;
  onClear: () => void;
  /** What the list shows now, such as "4 facturen · € 1.200,00". Read out when it changes. */
  result: string;
  /** Not where the page has it in view already. */
  isResultShown?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const filterButton = useRef<HTMLButtonElement>(null);
  const showButton = useRef<HTMLButtonElement>(null);
  const filters = choices.filter((choice) => choice !== false);
  const active = filters.filter((choice) => choice.chip);
  const searchable = count >= WORTH_SEARCHING || query !== "";
  const isFiltered = active.length > 0 || query !== "";
  if (!searchable && filters.length === 0 && !sort) return null;
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-end gap-2 lg:flex-wrap">
        {searchable && <SearchField value={query} onChange={onQuery} label={searchLabel} className="min-w-0 flex-1 lg:min-w-44" />}
        {!searchable && <span className="flex-1" />}
        {filters.map((choice) => (
          <span key={choice.label} className="contents max-lg:hidden">
            <FilterPill choice={choice} />
          </span>
        ))}
        {sort && <FilterPill choice={{ ...sort, chip: undefined }} />}
        {active.length > 0 && (
          <button type="button" onClick={onClear} className={cn(TEXT_BUTTON, "animate-cf-pop px-2 max-lg:hidden")}>
            <X className="size-4" aria-hidden="true" />
            {t("Wis filters")}
          </button>
        )}
        {filters.length > 0 && (
          <button
            ref={filterButton}
            type="button"
            aria-label={active.length > 0 ? t("cashflow.filtersActive", { count: String(active.length) }) : t("cashflow.filterAndSort")}
            onClick={() => setOpen(true)}
            className={cn(ROUND_BUTTON, "lg:hidden")}
          >
            <SlidersHorizontal className="size-[18px]" aria-hidden="true" />
            {active.length > 0 && (
              <span aria-hidden="true" className="absolute top-2 right-2 size-2.5 rounded-full border-2 border-fin-surface bg-fin-accent" />
            )}
          </button>
        )}
      </div>
      {active.length > 0 && (
        <div className="flex flex-wrap gap-2 lg:hidden">
          {active.map(({ label, chip, onClear: clear }) => (
            <button
              key={label}
              type="button"
              aria-label={t("cashflow.removeFilter", { name: chip ?? label })}
              onClick={() => {
                clear();
                filterButton.current?.focus();
              }}
              className={cn(
                "flex min-h-11 max-w-full animate-cf-pop cursor-pointer items-center gap-2 rounded-full bg-fin-raised pr-3 pl-4 text-sm font-semibold text-fin-fg hover:bg-fin-line",
                PRESS,
                FOCUS,
              )}
            >
              <span className="truncate">{chip}</span>
              <X className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
            </button>
          ))}
        </div>
      )}
      <p role="status" className={isFiltered && isResultShown ? "-mb-1 px-1 text-fin-meta font-medium text-fin-muted tabular-nums" : "sr-only"}>
        {result}
      </p>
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
          <div className="flex flex-col gap-5">
            {filters.map((choice) => (
              <FilterField key={choice.label} choice={choice} />
            ))}
          </div>
        </InfoWindow>
      )}
    </div>
  );
}
