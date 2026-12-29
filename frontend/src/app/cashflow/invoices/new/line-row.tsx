"use client";

import { Trash2 } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import { Disclosure } from "../../disclosure";
import { ONE_LINE, TEXT_BUTTON } from "../../styles";
import { lineSummary } from "./form-summaries";
import { type InvoiceLine, isBlankLine } from "./invoice-form-utils";
import { LineFields } from "./line-fields";

/** One line of the invoice: folded it says what, how much and the total. */
export function LineRow({ line, position, amount, rate, error, open, onToggle, onFocusInside, onChange, onRemove }: {
  line: InvoiceLine;
  position: number;
  amount: number;
  rate: number | null | undefined;
  error?: string;
  open: boolean;
  onToggle: (open: boolean) => void;
  /** A line that is open because something in it is wrong stays open once someone works in it. */
  onFocusInside: () => void;
  onChange: (change: (line: InvoiceLine) => InvoiceLine) => void;
  /** Not for the only line while it is still blank. */
  onRemove?: () => void;
}) {
  const { title, meta, missing } = lineSummary(line);
  return (
    <li id={`line-${line.localId}`} aria-label={t("cashflow.linePosition", { position: String(position) })} className="scroll-mt-22 scroll-mb-20">
      <Disclosure
        open={open}
        onToggle={onToggle}
        header={(isOpen) => (
          <>
            <span className="flex min-h-11 min-w-0 flex-1 flex-col justify-center gap-0.5 max-[19rem]:basis-full">
              <span className={cn(ONE_LINE, "text-fin-body font-semibold", missing && !isOpen ? "text-fin-danger" : "text-fin-fg")}>
                {missing && isOpen ? t("cashflow.linePosition", { position: String(position) }) : title}
              </span>
              {!isOpen && meta && <span className={cn(ONE_LINE, "text-fin-meta font-medium text-fin-muted")}>{meta}</span>}
            </span>
            <span className="fin-num shrink-0 text-base whitespace-nowrap text-fin-fg">{isBlankLine(line) ? "—" : formatEuro(amount)}</span>
          </>
        )}
      >
        <div onFocus={onFocusInside}>
          <LineFields line={line} rate={rate} error={error} onChange={onChange} />
          {onRemove && (
            <button type="button" onClick={onRemove} className={cn(TEXT_BUTTON, "mt-2 -mb-2 -ml-3")}>
              <Trash2 className="size-4" aria-hidden="true" />
              {t("cashflow.removeLine", { position: String(position) })}
            </button>
          )}
        </div>
      </Disclosure>
    </li>
  );
}
