"use client";

import { useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../cashflow-format";
import { Disclosure } from "../disclosure";
import { FOCUS, GROUP, ROW_TONE } from "../styles";
import type { ExpenseGroup } from "./expense-utils";

function Total({ label, total }: { label: string; total: number }) {
  return (
    <span className="block shrink-0">
      <span className="block text-fin-meta font-medium text-fin-muted">{label}</span>
      <span className="fin-num block text-fin-figure whitespace-nowrap text-fin-strong">{formatEuro(total)}</span>
    </span>
  );
}

/**
 * What was spent, and folded behind it what the money went to. A press on a category shows only its expenses, a second
 * press shows all of them again.
 */
export function SpentSummary({ label, total, groups, chosen, onChoose }: {
  label: string;
  /** Of the list as it is shown, so of the chosen category alone when there is one. */
  total: number;
  /** Every category, also while one of them is chosen. */
  groups: ExpenseGroup[];
  chosen: string;
  onChoose: (category: string) => void;
}) {
  const [open, setOpen] = useState(false);
  if (groups.length === 0) {
    return (
      <div className={cn(GROUP, ROW_TONE, "px-4 py-2.5")}>
        <Total label={label} total={total} />
      </div>
    );
  }
  const highest = Math.max(...groups.map((group) => group.total));
  return (
    <div className={GROUP}>
      <Disclosure
        open={open}
        onToggle={setOpen}
        header={(isOpen) => (
          <span className="flex min-w-0 flex-1 flex-col justify-between gap-x-2 min-[360px]:flex-row min-[360px]:items-end">
            <Total label={label} total={total} />
            {isOpen || chosen ? (
              <span className="pb-0.5 text-sm font-semibold text-fin-fg min-[360px]:-mr-1.5">{t("cashflow.perCategory")}</span>
            ) : (
              <span className="flex min-w-0 gap-1 pb-0.5 text-fin-meta min-[360px]:-mr-1.5 min-[360px]:flex-col min-[360px]:gap-0 min-[360px]:text-right">
                <span className="shrink-0 font-medium text-fin-muted">
                  <span className="sr-only">{t("cashflow.perCategory")}: </span>
                  {t("cashflow.mostSpentOn")}
                </span>
                <span className="truncate font-semibold text-fin-fg">{groups[0].key}</span>
              </span>
            )}
          </span>
        )}
      >
        <ul aria-label={t("cashflow.perCategory")} className="-mx-2">
          {groups.map(({ key, total: spent }) => {
            const active = key === chosen;
            const quiet = chosen !== "" && !active;
            return (
              <li key={key}>
                <button
                  type="button"
                  aria-pressed={active}
                  onClick={() => onChoose(active ? "" : key)}
                  className={cn(
                    "flex min-h-12 w-full cursor-pointer flex-col justify-center gap-1.5 rounded-xl px-2 py-1.5 text-left transition-colors hover:bg-fin-raised",
                    FOCUS,
                    active && "bg-fin-raised",
                  )}
                >
                  <span className={cn("flex w-full items-baseline justify-between gap-3 text-sm", quiet ? "text-fin-muted" : "text-fin-fg")}>
                    <span className="min-w-0 truncate font-medium">{key}</span>
                    <span className="shrink-0 font-semibold tabular-nums">{formatEuro(spent)}</span>
                  </span>
                  <span className="block h-1 w-full" aria-hidden="true">
                    <span
                      className={cn("block h-full rounded-full", quiet ? "bg-fin-ring" : "bg-fin-seg")}
                      style={{ width: highest > 0 ? `${Math.max((spent / highest) * 100, 0)}%` : 0 }}
                    />
                  </span>
                </button>
              </li>
            );
          })}
        </ul>
      </Disclosure>
    </div>
  );
}
