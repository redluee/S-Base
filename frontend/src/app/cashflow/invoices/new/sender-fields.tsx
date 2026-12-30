"use client";

import { Plus } from "lucide-react";
import { useState } from "react";
import type { CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Disclosure } from "../../disclosure";
import { Field, SelectInput } from "../../field";
import { SECTIONS } from "../../hues";
import { TEXT_BUTTON } from "../../styles";
import { TradeNameWindow } from "../../trade-names/trade-name-window";
import { senderGap } from "./form-summaries";
import type { InvoiceForm } from "./use-invoice-form";

/** Who sends the invoice. Its window is outside the folded part, which may fold under it. */
export function SenderFields({ form }: { form: InvoiceForm }) {
  const { values, tradeName, gaps } = form;
  const [editing, setEditing] = useState<{ tradeName?: CashflowTradeName } | null>(null);
  const isIncomplete = ["iban", "senderAddress", "vatNumber"].some((detail) => gaps.has(`cashflow.missing.${detail}`));
  return (
    <>
      <Disclosure
        label={t("cashflow.sender")}
        attention={senderGap(values, gaps)}
        look={SECTIONS.business}
        value={tradeName?.displayName ?? t("cashflow.noTradeName")}
      >
        <Field label={t("cashflow.sender")} hideLabel hint={tradeName ? undefined : t("cashflow.senderHint")}>
          <SelectInput value={values.tradeNameId} onChange={(event) => form.chooseSender(Number(event.target.value) || "")}>
            <option value="">{t("cashflow.noTradeName")}</option>
            {form.tradeNames.map((item) => (
              <option key={item.id} value={item.id}>
                {item.displayName}
              </option>
            ))}
          </SelectInput>
        </Field>
        {!tradeName && (
          <button type="button" onClick={() => setEditing({})} className={cn(TEXT_BUTTON, "-ml-3")}>
            <Plus className="size-4" aria-hidden="true" />
            {t("Nieuwe handelsnaam")}
          </button>
        )}
        {tradeName && isIncomplete && (
          <button type="button" onClick={() => setEditing({ tradeName })} className={cn(TEXT_BUTTON, "-ml-3")}>
            {t("cashflow.completeTradeName")}
          </button>
        )}
      </Disclosure>
      {editing && (
        <TradeNameWindow
          {...editing}
          onClose={() => setEditing(null)}
          onSaved={(saved) => {
            setEditing(null);
            form.tradeNameSaved(saved);
          }}
        />
      )}
    </>
  );
}
