"use client";

import { SlidersHorizontal } from "lucide-react";
import { type ReactNode, useId, useState } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { SearchField } from "./search-field";
import { FOCUS, SECONDARY_BUTTON, TEXT_BUTTON } from "./styles";

/** Search with the filters behind a button on a phone, and next to it from a tablet on. */
export function FilterBar({ query, onQuery, searchLabel, active, onClear, children }: {
  query: string;
  onQuery: (query: string) => void;
  searchLabel: string;
  /** How many filters are set, not counting the search. */
  active: number;
  onClear: () => void;
  children: ReactNode;
}) {
  const id = useId();
  const [open, setOpen] = useState(active > 0);
  return (
    <div className="space-y-3">
      <div className="flex gap-2">
        <SearchField value={query} onChange={onQuery} label={searchLabel} className="min-w-0 flex-1" />
        <Button
          variant="outline"
          aria-expanded={open}
          aria-controls={id}
          onClick={() => setOpen(!open)}
          className={cn(SECONDARY_BUTTON, "sm:hidden")}
        >
          <SlidersHorizontal aria-hidden="true" />
          {t("cashflow.filters")}
          {active > 0 && ` (${active})`}
        </Button>
      </div>
      <div id={id} className={cn("flex-wrap items-center gap-2 sm:flex", open ? "grid grid-cols-2 max-[22rem]:grid-cols-1" : "hidden")}>
        {children}
        {(active > 0 || query) && (
          <button type="button" onClick={onClear} className={TEXT_BUTTON}>
            {t("Wis filters")}
          </button>
        )}
      </div>
    </div>
  );
}

/** One choice out of a few, with how many records each would show. */
export function CountTabs({ label, value, options, onChange }: {
  label: string;
  value: string;
  options: { value: string; label: string; count: number }[];
  onChange: (value: string) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-1.5">
      {options.map((option) => {
        const active = option.value === value;
        return (
          <button
            key={option.value}
            type="button"
            aria-pressed={active}
            onClick={() => onChange(option.value)}
            className={cn(
              "flex min-h-9 cursor-pointer items-center gap-1.5 rounded-lg px-3 text-sm font-medium transition-colors max-sm:min-h-11 pointer-coarse:min-h-11",
              FOCUS,
              active ? "bg-secondary text-foreground ring-1 ring-brand" : "text-muted-foreground ring-1 ring-border hover:bg-secondary/50 hover:text-foreground",
            )}
          >
            {option.label}
            <span className="tabular-nums">{option.count}</span>
          </button>
        );
      })}
    </div>
  );
}
