"use client";

import { Plus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CARD, SECONDARY_BUTTON, SECTION_TITLE } from "../../styles";
import { LINE_COLUMNS, LineRow } from "./line-row";
import type { InvoiceForm } from "./use-invoice-form";

const COLUMNS = ["Type", "Datum", "Omschrijving", "Aantal", "cashflow.unitPrice", "Totaal"];

function focusLine(localId: string) {
  requestAnimationFrame(() =>
    document.getElementById(`line-${localId}`)?.querySelector<HTMLElement>("[data-line-description]")?.focus(),
  );
}

export function LinesSection({ form }: { form: InvoiceForm }) {
  const { lines, amounts, rate, errors } = form;
  return (
    <section aria-labelledby="invoice-form-lines" className={cn(CARD, "p-4 sm:p-5")}>
      <h2 id="invoice-form-lines" className={SECTION_TITLE}>
        {t("Factuurregels")}
      </h2>
      <div
        aria-hidden="true"
        className={cn("mt-3 hidden gap-2 border-b border-border pb-2 text-[0.8125rem] font-medium text-muted-foreground lg:grid", LINE_COLUMNS)}
      >
        {COLUMNS.map((label, index) => (
          <span key={label} className={cn(index >= 3 && "text-right")}>
            {t(label)}
          </span>
        ))}
      </div>
      <ul className="divide-y divide-border lg:divide-y-0 lg:pt-1">
        {lines.map((line, index) => (
          <LineRow
            key={line.localId}
            line={line}
            position={index + 1}
            amount={amounts[index]}
            rate={rate}
            error={index === 0 ? errors.lines : undefined}
            onChange={(change) => form.changeLine(line.localId, change)}
            onRemove={() => form.removeLine(line.localId)}
          />
        ))}
      </ul>
      <Button
        type="button"
        variant="outline"
        onClick={() => focusLine(form.addLine())}
        className={cn(SECONDARY_BUTTON, "mt-1 max-sm:w-full")}
      >
        <Plus aria-hidden="true" />
        {t("Regel toevoegen")}
      </Button>
    </section>
  );
}
