"use client";

import { ChevronDown } from "lucide-react";
import { useId, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { AnimatedEuro } from "../animated-euro";
import { formatEuro } from "../cashflow-format";
import { BAND, type Look, SOLID } from "../hues";
import { RowIcon } from "../icon-tile";
import { rowDelay } from "../list-row";
import { CARD, FOCUS, INSET_FOCUS, ONE_LINE, PRESS } from "../styles";
import type { ExpenseGroup } from "./expense-utils";

const partOf = (part: number, whole: number) => (whole > 0 ? Math.max((part / whole) * 100, 0) : 0);

/** All of it as one bar, in which each category has its own part. */
function Parts({ groups, chosen, lookOf }: { groups: ExpenseGroup[]; chosen: string; lookOf: (category: string) => Look }) {
  const shown = groups.filter((group) => group.total > 0);
  const whole = shown.reduce((sum, group) => sum + group.total, 0);
  return (
    <span aria-hidden="true" className="flex h-3 origin-left animate-cf-widen gap-0.5 overflow-hidden rounded-full">
      {shown.map(({ key, total }) => (
        <span
          key={key}
          style={{ width: `${partOf(total, whole)}%` }}
          className={cn("min-w-1 transition-[width,opacity] duration-560 ease-fin-out", SOLID[lookOf(key).hue], chosen !== "" && chosen !== key && "opacity-25")}
        />
      ))}
    </span>
  );
}

/**
 * What was spent and what the money went to: folded in on a phone, always in view on a desktop. A press on a category
 * shows only its expenses, a second press shows all of them again.
 */
export function SpentSummary({ label, total, groups, chosen, onChoose, lookOf }: {
  label: string;
  /** Of the list as it is shown, so of the chosen category alone when there is one. */
  total: number;
  /** Every category, also while one of them is chosen. */
  groups: ExpenseGroup[];
  chosen: string;
  onChoose: (category: string) => void;
  lookOf: (category: string) => Look;
}) {
  const [open, setOpen] = useState(false);
  const listId = useId();
  const highest = Math.max(...groups.map((group) => group.total), 0);
  return (
    <section aria-label={label} className={cn(CARD, "overflow-hidden", BAND.expenses)}>
      <div className="flex flex-col gap-3 p-4 sm:p-5">
        <div>
          <p className="text-fin-meta font-medium text-fin-subtle">{label}</p>
          <p className="fin-num text-fin-figure text-fin-strong wrap-anywhere">
            <AnimatedEuro amount={total} />
          </p>
        </div>
        {groups.length > 0 && <Parts groups={groups} chosen={chosen} lookOf={lookOf} />}
      </div>
      {groups.length > 0 && (
        <>
          <button
            type="button"
            aria-expanded={open}
            aria-controls={listId}
            onClick={() => setOpen(!open)}
            className={cn("-mt-2 flex min-h-12 w-full cursor-pointer items-center justify-between gap-3 px-4 text-sm font-semibold text-fin-fg sm:px-5 xl:hidden", INSET_FOCUS)}
          >
            {t("cashflow.perCategory")}
            <ChevronDown className={cn("size-4 text-fin-muted transition-transform duration-450 ease-fin-pop", open && "rotate-180")} aria-hidden="true" />
          </button>
          <ul id={listId} aria-label={t("cashflow.perCategory")} className={cn("px-2 pb-3 sm:px-3 xl:block", !open && "max-xl:hidden")}>
            {groups.map(({ key, total: spent }, index) => {
              const active = key === chosen;
              const look = lookOf(key);
              return (
                <li key={key} className="animate-cf-row" style={rowDelay(index)}>
                  <button
                    type="button"
                    aria-pressed={active}
                    onClick={() => onChoose(active ? "" : key)}
                    className={cn(
                      "flex min-h-14 w-full cursor-pointer items-center gap-3 rounded-fin-field px-2 py-1.5 text-left hover:bg-fin-fg/6",
                      active && "bg-fin-fg/8",
                      PRESS,
                      FOCUS,
                    )}
                  >
                    <RowIcon {...look} />
                    <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                      <span className="flex w-full items-baseline justify-between gap-3 text-sm text-fin-fg">
                        <span className={cn(ONE_LINE, "min-w-0 font-medium")}>{key}</span>
                        <span className="fin-num shrink-0">{formatEuro(spent)}</span>
                      </span>
                      <span className="block h-1.5 w-full overflow-hidden rounded-full bg-fin-fg/8" aria-hidden="true">
                        <span
                          className={cn("block h-full origin-left animate-cf-widen rounded-full transition-[width] duration-560 ease-fin-out", SOLID[look.hue])}
                          style={{ width: `${partOf(spent, highest)}%` }}
                        />
                      </span>
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        </>
      )}
    </section>
  );
}
