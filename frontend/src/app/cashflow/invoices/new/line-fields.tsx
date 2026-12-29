"use client";

import { INVOICE_LINE_TYPES, type InvoiceLineType } from "@backend/shared/cashflow";
import { Fragment } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { AmountInput, Field, SelectInput, TextInput } from "../../field";
import { type InvoiceLine, withLineType } from "./invoice-form-utils";

const TYPES: Record<InvoiceLineType, { label: string; quantity?: string; price?: string }> = {
  hours: { label: "Uren", quantity: "uur", price: "per uur" },
  service: { label: "Dienst" },
  travel_costs: { label: "Reiskosten", quantity: "km", price: "per km" },
  discount: { label: "Korting" },
};

const wrongQuantity = (quantity: number) => (quantity === 0 ? t("cashflow.quantityInvalid") : undefined);
const wrongAmount = (discount: number) => (discount <= 0 ? t("cashflow.discountInvalid") : undefined);
const wrongPercentage = (discount: number) => (discount <= 0 || discount > 100 ? t("cashflow.discountInvalid") : undefined);

/** Everything about one line, in the order in which it is thought of. */
export function LineFields({ line, rate, error, onChange }: {
  line: InvoiceLine;
  rate: number | null | undefined;
  error?: string;
  onChange: (change: (line: InvoiceLine) => InvoiceLine) => void;
}) {
  const set = (part: Partial<InvoiceLine>) => onChange((current) => ({ ...current, ...part }));
  const { quantity, price } = TYPES[line.type];
  const isPercentage = line.discountType === "percentage";
  return (
    <div className="grid grid-cols-2 items-start gap-x-3 gap-y-4 max-[19rem]:*:col-span-2 sm:grid-cols-3">
      <Field label={t("Type")} className="col-span-2 sm:col-span-1">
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
      <Field label={t("Omschrijving")} error={error} className="col-span-2">
        <TextInput
          data-line-description
          value={line.taskDescription}
          onChange={(event) => set({ taskDescription: event.target.value })}
        />
      </Field>
      {line.type === "discount" ? (
        <Fragment key="discount">
          <Field label={t("Kortingstype")}>
            <SelectInput
              value={line.discountType}
              onChange={(event) => set({ discountType: event.target.value === "amount" ? "amount" : "percentage" })}
            >
              <option value="percentage">%</option>
              <option value="amount">€</option>
            </SelectInput>
          </Field>
          <Field label={t("Korting")}>
            <AmountInput
              kind={isPercentage ? "quantity" : "money"}
              unit={isPercentage ? "%" : undefined}
              value={line.discountValue}
              onValue={(discountValue) => set({ discountValue })}
              check={isPercentage ? wrongPercentage : wrongAmount}
              className={cn(isPercentage && "pr-9")}
            />
          </Field>
        </Fragment>
      ) : (
        <Fragment key="priced">
          <Field label={t("Aantal")}>
            <AmountInput
              kind="quantity"
              unit={quantity && t(quantity)}
              placeholder="1"
              value={line.quantity}
              onValue={(value) => set({ quantity: value })}
              check={wrongQuantity}
              className={cn(quantity && "pr-12")}
            />
          </Field>
          <Field label={t("cashflow.unitPrice")}>
            <AmountInput
              unit={price && t(price)}
              value={line.unitPrice}
              onValue={(unitPrice) => set({ unitPrice, typedPrice: unitPrice !== "" })}
              className={cn(price && "pr-17")}
            />
          </Field>
        </Fragment>
      )}
      <Field label={t("Datum")} className="col-span-2 sm:col-span-1">
        <TextInput type="date" value={line.date} onChange={(event) => set({ date: event.target.value })} />
      </Field>
    </div>
  );
}
