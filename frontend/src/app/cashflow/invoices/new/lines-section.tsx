"use client";

import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Plus } from "lucide-react";
import type { InvoiceLine, LineType, DiscountType } from "./invoice-form-utils";
import { formatEuro } from "../../cashflow-format";
import { LINE_COLUMNS, LineRow } from "./line-row";

export function LinesSection({
  addLine,
  fieldErrors,
  isKor,
  lines,
  removeLine,
  total,
  updateLine,
}: {
  addLine: () => void;
  fieldErrors: Record<string, string | undefined>;
  isKor: boolean;
  lines: InvoiceLine[];
  removeLine: (id: string) => void;
  total: number;
  updateLine: (id: string, field: keyof InvoiceLine, value: LineType | DiscountType | string | number) => void;
}) {
  return (
        <div className="space-y-4 p-4 sm:p-5 bg-zinc-900 border border-zinc-800 rounded-xl">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-zinc-300">{t("Factuurregels")}</h2>
            <button type="button" onClick={addLine} className="flex min-h-11 items-center gap-1 text-xs text-blue-400 hover:text-blue-300 cursor-pointer">
              <Plus className="size-3.5" />{t("Regel toevoegen")}
            </button>
          </div>
          {fieldErrors.lines && (
            <p role="alert" className="text-xs text-rose-400 font-medium">{fieldErrors.lines}</p>
          )}
  
          <div aria-hidden="true" className={cn("hidden gap-2 border-b border-zinc-800 pb-1 sm:grid", LINE_COLUMNS)}>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase">{t("Type")}</span>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase">{t("Datum")}</span>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase">{t("Omschrijving")}</span>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase text-center">{t("Aantal")}</span>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase text-right">{t("Prijs / eenheid (€)")}</span>
            <span className="text-[10px] font-semibold text-zinc-500 uppercase text-right">{t("Totaal (€)")}</span>
            <span />
          </div>
  
          <div className="space-y-3 sm:space-y-2.5">
            {lines.map((line, idx) => (
              <LineRow
                key={line.localId}
                line={line}
                position={idx + 1}
                onUpdate={(field, value) => updateLine(line.localId, field, value)}
                onRemove={() => removeLine(line.localId)}
              />
            ))}
          </div>
  
          <div className="flex justify-end pt-3 border-t border-zinc-800">
            <div className="text-right">
              <p className="text-xs text-zinc-400">{t("Factuurtotaal")}</p>
              <p className="text-xl font-bold text-white">{formatEuro(total)}</p>
              {isKor && (
                <p className="text-[10px] text-zinc-500 mt-0.5">{t("Excl. BTW (KOR)")}</p>
              )}
            </div>
          </div>
        </div>
  );
}
