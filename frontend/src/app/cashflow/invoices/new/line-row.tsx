"use client";

import { INVOICE_LINE_TYPES, type InvoiceLineType } from "@backend/shared/cashflow";
import { Trash2 } from "lucide-react";
import { Fragment } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import { AmountInput, Field, SelectInput, TextInput } from "../../field";
import { FOCUS } from "../../styles";
import { type InvoiceLine, withLineType } from "./invoice-form-utils";

export const LINE_COLUMNS = "lg:grid-cols-[8.25rem_9.5rem_minmax(0,1fr)_6.5rem_8.5rem_6rem_2.25rem]";

const TYPES: Record<InvoiceLineType, { label: string; quantity?: string; price?: string }> = {
  hours: { label: "Uren", quantity: "uur", price: "per uur" },
  service: { label: "Dienst" },
  travel_costs: { label: "Reiskosten", quantity: "km", price: "per km" },
  discount: { label: "Korting" },
};

/** One line. The column titles are only read out from a wide screen on, where they stand above the lines. */
export function LineRow({ line, position, amount, rate, error, onChange, onRemove }: {
  line: InvoiceLine;
  position: number;
  amount: number;
  rate: number | null | undefined;
  error?: string;
  onChange: (change: (line: InvoiceLine) => InvoiceLine) => void;
  onRemove: () => void;
}) {
  const set = (part: Partial<InvoiceLine>) => onChange((current) => ({ ...current, ...part }));
  const { quantity, price } = TYPES[line.type];
  const name = t("cashflow.linePosition", { position: String(position) });
  return (
    <li
      id={`line-${line.localId}`}
      aria-label={name}
      className={cn("grid grid-cols-2 items-start gap-x-3 gap-y-3 py-4 lg:gap-x-2 lg:py-2", LINE_COLUMNS)}
    >
      <Field label={t("Type")} hideLabel="lg" className="max-[22rem]:col-span-2">
        <SelectInput
          value={line.type}
          onChange={(event) => {
            const type = INVOICE_LINE_TYPES.find((value) => value === event.target.value) ?? "hours";
            onChange((current) => withLineType(current, type, rate));
          }}
        >
          {INVOICE_LINE_TYPES.map((type) => (
            <option key={type} value={type}>
              {t(TYPES[type].label)}
            </option>
          ))}
        </SelectInput>
      </Field>
      <Field label={t("Datum")} hideLabel="lg" className="max-[22rem]:col-span-2">
        <TextInput type="date" value={line.date} onChange={(event) => set({ date: event.target.value })} className="lg:px-2" />
      </Field>
      <Field label={t("Omschrijving")} hideLabel="lg" error={error} className="col-span-2 lg:col-span-1">
        <TextInput
          data-line-description
          value={line.taskDescription}
          onChange={(event) => set({ taskDescription: event.target.value })}
        />
      </Field>
      {line.type === "discount" ? (
        <Fragment key="discount">
          <Field label={t("Kortingstype")} hideLabel="lg">
            <SelectInput
              value={line.discountType}
              onChange={(event) => set({ discountType: event.target.value === "amount" ? "amount" : "percentage" })}
            >
              <option value="percentage">%</option>
              <option value="amount">€</option>
            </SelectInput>
          </Field>
          <Field label={t("Korting")} hideLabel="lg">
            <AmountInput
              kind={line.discountType === "amount" ? "money" : "quantity"}
              unit={line.discountType === "percentage" ? "%" : undefined}
              value={line.discountValue}
              onValue={(discountValue) => set({ discountValue })}
              className={cn("text-right", line.discountType === "percentage" && "pr-8")}
            />
          </Field>
        </Fragment>
      ) : (
        <Fragment key="priced">
          <Field label={t("Aantal")} hideLabel="lg">
            <AmountInput
              kind="quantity"
              unit={quantity && t(quantity)}
              placeholder="1"
              value={line.quantity}
              onValue={(value) => set({ quantity: value })}
              className={cn("text-right", quantity && "pr-10")}
            />
          </Field>
          <Field label={t("cashflow.unitPrice")} hideLabel="lg">
            <AmountInput
              unit={price && t(price)}
              value={line.unitPrice}
              onValue={(unitPrice) => set({ unitPrice, typedPrice: unitPrice !== "" })}
              className={cn("text-right", price && "pr-16")}
            />
          </Field>
        </Fragment>
      )}
      <p className="flex min-h-11 items-center gap-2 text-sm lg:min-h-9 lg:justify-end">
        <span className="text-muted-foreground lg:sr-only">{t("Regeltotaal")}</span>
        <span className="font-medium text-foreground tabular-nums">{formatEuro(amount)}</span>
      </p>
      <button
        type="button"
        onClick={onRemove}
        aria-label={t("cashflow.removeLine", { position: String(position) })}
        className={cn(
          "flex size-11 cursor-pointer items-center justify-center justify-self-end rounded-lg text-muted-foreground transition-colors hover:bg-secondary hover:text-destructive lg:size-9 pointer-coarse:size-11",
          FOCUS,
        )}
      >
        <Trash2 className="size-4" aria-hidden="true" />
      </button>
    </li>
  );
}
