"use client";

import { sumAmounts } from "@backend/shared/cashflow";
import { Plus } from "lucide-react";
import { useId } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { GROUP, SECTION_TITLE, TEXT_BUTTON } from "../../styles";
import { VatLines } from "../vat-lines";
import { isBlankLine } from "./invoice-form-utils";
import { LineRow } from "./line-row";
import type { InvoiceForm } from "./use-invoice-form";

/** Brings a line into view once it has its new height, and gives the focus to the part of it that `target` finds. */
function showLine(localId: string, target?: string) {
  requestAnimationFrame(() => {
    const line = document.getElementById(`line-${localId}`);
    if (target) line?.querySelector<HTMLElement>(target)?.focus({ preventScroll: true });
    line?.scrollIntoView({ block: "nearest" });
    // On a low screen not all of it fits: then at least where it starts.
    line?.querySelector("button")?.scrollIntoView({ block: "nearest" });
  });
}

/** What is charged. One line is open at a time; the others say what they are. */
export function LinesSection({ form }: { form: InvoiceForm }) {
  const { values, lines, amounts, vat, gaps, rate, errors, openLine, setOpenLine } = form;
  const titleId = useId();
  return (
    <section aria-labelledby={titleId} className="flex flex-col gap-2">
      <h2 id={titleId} className={cn(SECTION_TITLE, "px-1")}>
        {t("Factuurregels")}
      </h2>
      <ul aria-labelledby={titleId} className={GROUP}>
        {lines.map((line, index) => (
          <LineRow
            key={line.localId}
            line={line}
            isKor={values.isKor}
            position={index + 1}
            amount={amounts[index]}
            rate={rate}
            error={index === 0 ? errors.lines : undefined}
            open={openLine === line.localId}
            onToggle={(open) => {
              setOpenLine(open ? line.localId : null);
              if (open) showLine(line.localId);
            }}
            onFocusInside={() => setOpenLine(line.localId)}
            onChange={(change) => form.changeLine(line.localId, change)}
            onRemove={lines.length > 1 || !isBlankLine(line) ? () => showLine(form.removeLine(line.localId), "button") : undefined}
          />
        ))}
      </ul>
      <button
        type="button"
        onClick={() => showLine(form.addLine(), "[data-line-description]")}
        className={cn(TEXT_BUTTON, "self-start")}
      >
        <Plus className="size-4" aria-hidden="true" />
        {t("Regel toevoegen")}
      </button>
      <VatLines groups={vat} net={sumAmounts(amounts)} />
      <div role="status" className="flex flex-col items-start px-4 text-sm font-medium text-fin-danger empty:hidden">
        {gaps.has("cashflow.missing.vat") && t("cashflow.missing.vat")}
        {gaps.has("cashflow.missing.kor") && (
          <>
            {t("cashflow.missing.kor")}
            <button type="button" onClick={() => form.set({ isKor: false })} className={cn(TEXT_BUTTON, "-ml-3")}>
              {t("cashflow.kor.turnOff")}
            </button>
          </>
        )}
      </div>
    </section>
  );
}
