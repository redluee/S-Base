"use client";

import { ChevronDown } from "lucide-react";
import { useId, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../cashflow-format";
import { CARD, ROW_FOCUS, SECTION_TITLE } from "../styles";
import type { ExpenseGroup } from "./expense-utils";

/** What the money went to. A press on a category shows only its expenses, a second press shows all of them again. */
export function CategoryBreakdown({ groups, chosen, onChoose }: {
  groups: ExpenseGroup[];
  chosen: string;
  onChoose: (category: string) => void;
}) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const highest = Math.max(...groups.map((group) => group.total), 0);
  return (
    <section aria-labelledby={`${id}-title`} className={cn(CARD, "overflow-hidden")}>
      <h2 id={`${id}-title`} className={SECTION_TITLE}>
        <span className="hidden px-4 pt-4 pb-2 lg:block">{t("cashflow.perCategory")}</span>
        <button
          type="button"
          aria-expanded={open}
          aria-controls={id}
          onClick={() => setOpen(!open)}
          className={cn("flex min-h-12 w-full cursor-pointer items-center justify-between px-4 lg:hidden", ROW_FOCUS)}
        >
          {t("cashflow.perCategory")}
          <ChevronDown className={cn("size-4 text-muted-foreground transition-transform", open && "rotate-180")} aria-hidden="true" />
        </button>
      </h2>
      <ul id={id} className={cn("pb-2 lg:block", !open && "hidden")}>
        {groups.map(({ key, total }) => {
          const active = key === chosen;
          return (
            <li key={key}>
              <button
                type="button"
                aria-pressed={active}
                onClick={() => onChoose(active ? "" : key)}
                className={cn(
                  "block w-full cursor-pointer px-4 py-2 text-left text-sm transition-colors hover:bg-secondary/40",
                  ROW_FOCUS,
                  active && "bg-secondary",
                )}
              >
                <span className="flex justify-between gap-3">
                  <span className={cn("min-w-0 wrap-anywhere", chosen && !active ? "text-muted-foreground" : "text-foreground")}>{key}</span>
                  <span className="font-medium text-foreground tabular-nums">{formatEuro(total)}</span>
                </span>
                <span className="mt-1.5 block h-1.5" aria-hidden="true">
                  <span
                    className="block h-full rounded-r bg-[#d95926]"
                    style={{ width: highest > 0 ? `${Math.max((total / highest) * 100, 0)}%` : 0 }}
                  />
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
