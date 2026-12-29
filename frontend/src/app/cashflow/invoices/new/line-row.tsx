import { Trash2 } from "lucide-react";
import type { ComponentProps, ReactNode } from "react";
import { IconAction } from "@/app/cashflow/icon-action";
import { Input } from "@/components/ui/input";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import type { DiscountType, InvoiceLine, LineType } from "./invoice-form-utils";

export const LINE_COLUMNS = "sm:grid-cols-[105px_125px_1fr_95px_115px_95px_32px]";

const SELECT =
  "h-11 w-full rounded-lg border border-zinc-700 bg-zinc-800 px-2 text-xs text-white focus:border-blue-500 focus:outline-none sm:h-9";
const INPUT = "h-11 border-zinc-700 bg-zinc-800 text-sm sm:h-9";

const QUANTITY_UNITS: Partial<Record<LineType, string>> = { hours: "uur", travel_costs: "km" };
const PRICE_UNITS: Partial<Record<LineType, string>> = { hours: "per uur", travel_costs: "per km" };

/** The column headings carry the label on wide screens; there it is only read out. */
function LineField({ label, className, children }: { label: ReactNode; className?: string; children: ReactNode }) {
  return (
    <label className={cn("block min-w-0", className)}>
      <span className="mb-1 block text-[11px] text-zinc-400 sm:sr-only">{label}</span>
      {children}
    </label>
  );
}

function AmountInput({
  value,
  onValue,
  unit,
  className,
  ...props
}: { value: number | ""; onValue: (value: number | "") => void; unit?: string } & Omit<
  ComponentProps<typeof Input>,
  "value" | "onChange" | "type"
>) {
  return (
    <span className="relative flex items-center">
      <Input
        {...props}
        type="number"
        min="0"
        value={value === 0 ? "" : value}
        onChange={(e) => onValue(e.target.value === "" ? "" : Number(e.target.value))}
        className={cn(INPUT, className)}
      />
      {unit && <span className="pointer-events-none absolute right-2 text-[11px] text-zinc-400">{t(unit)}</span>}
    </span>
  );
}

export function LineRow({
  line,
  position,
  onUpdate,
  onRemove,
}: {
  line: InvoiceLine;
  position: number;
  onUpdate: (field: keyof InvoiceLine, value: LineType | DiscountType | string | number) => void;
  onRemove: () => void;
}) {
  const isDiscount = line.type === "discount";
  const priceUnit = PRICE_UNITS[line.type];
  return (
    <div
      role="group"
      aria-label={t("cashflow.linePosition", { position: String(position) })}
      className={cn(
        "grid grid-cols-2 items-center gap-2 rounded-lg border border-zinc-800/80 bg-zinc-950/60 p-3.5 sm:rounded-none sm:border-0 sm:bg-transparent sm:p-0",
        LINE_COLUMNS,
      )}
    >
      <span className="order-first font-mono text-xs font-bold text-zinc-500 sm:hidden">#{position}</span>

      <LineField label={t("Type")}>
        <select value={line.type} onChange={(e) => onUpdate("type", e.target.value as LineType)} className={SELECT}>
          <option value="hours">{t("Uren")}</option>
          <option value="service">{t("Dienst")}</option>
          <option value="travel_costs">{t("Reiskosten")}</option>
          <option value="discount">{t("Korting")}</option>
        </select>
      </LineField>

      <LineField label={t("Datum (optioneel)")}>
        <Input
          type="date"
          value={line.date}
          onChange={(e) => onUpdate("date", e.target.value)}
          className={cn(INPUT, "px-1.5 text-xs text-white")}
        />
      </LineField>

      <LineField label={t("Omschrijving")} className="col-span-2 sm:col-span-1">
        <Input
          placeholder={t("Omschrijving")}
          value={line.taskDescription}
          onChange={(e) => onUpdate("taskDescription", e.target.value)}
          className={INPUT}
        />
      </LineField>

      <LineField label={t(isDiscount ? "Kortingstype" : "Aantal")}>
        {isDiscount ? (
          <select
            value={line.discountType}
            onChange={(e) => onUpdate("discountType", e.target.value as DiscountType)}
            className={SELECT}
          >
            <option value="percentage">{t("Percentage (%)")}</option>
            <option value="amount">{t("Bedrag (€)")}</option>
          </select>
        ) : (
          <AmountInput
            value={line.quantity}
            onValue={(value) => onUpdate("quantity", value)}
            unit={QUANTITY_UNITS[line.type]}
            step="0.5"
            placeholder="1"
            className="pr-8 sm:text-center"
          />
        )}
      </LineField>

      <LineField label={t(isDiscount ? "Korting" : "Prijs per eenheid (€)")}>
        <AmountInput
          value={isDiscount ? line.discountValue : line.unitPrice}
          onValue={(value) => onUpdate(isDiscount ? "discountValue" : "unitPrice", value)}
          unit={priceUnit}
          step="0.01"
          placeholder="0"
          className={cn("text-right", priceUnit && "pr-14")}
        />
      </LineField>

      <div className="col-span-2 flex items-center justify-between border-t border-zinc-800 pt-2 sm:col-span-1 sm:block sm:border-0 sm:pt-0">
        <span className="text-xs font-medium text-zinc-400 sm:sr-only">{t("Regeltotaal")}:</span>
        <span
          className={cn(
            "text-sm font-semibold sm:flex sm:h-9 sm:items-center sm:justify-end sm:rounded-lg sm:border sm:border-zinc-700 sm:px-3 sm:font-normal",
            line.totalCost < 0 ? "text-emerald-400 sm:bg-emerald-500/10" : "text-white sm:bg-zinc-800/50 sm:text-zinc-300",
          )}
        >
          {formatEuro(line.totalCost)}
        </span>
      </div>

      <div className="order-first justify-self-end sm:order-none sm:justify-self-center">
        <IconAction icon={Trash2} label={t("Regel verwijderen")} subject={`#${position}`} tone="danger" onClick={onRemove} />
      </div>
    </div>
  );
}
