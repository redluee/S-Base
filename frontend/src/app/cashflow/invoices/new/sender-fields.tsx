"use client";

import { DEFAULT_VAT_RATE } from "@backend/shared/cashflow";
import { Plus } from "lucide-react";
import { useId, useState } from "react";
import { Switch } from "@/components/ui/switch";
import type { CashflowTradeName } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Disclosure } from "../../disclosure";
import { Field, SelectInput } from "../../field";
import { ONE_LINE, TEXT_BUTTON } from "../../styles";
import { TradeNameWindow } from "../../trade-names/trade-name-window";
import { korHint } from "../../kor-text";
import { senderGap } from "./form-summaries";
import type { InvoiceForm } from "./use-invoice-form";

/** Who sends the invoice and whether the KOR applies. Its window is outside the folded part, which may fold under it. */
export function SenderFields({ form }: { form: InvoiceForm }) {
  const { values, set, tradeName, gaps } = form;
  const [editing, setEditing] = useState<{ tradeName?: CashflowTradeName } | null>(null);
  const korId = useId();
  const isIncomplete = ["iban", "senderAddress", "vatNumber"].some((detail) => gaps.has(`cashflow.missing.${detail}`));
  return (
    <>
      <Disclosure
        label={t("cashflow.senderAndKor")}
        attention={senderGap(values, gaps)}
        value={
          // A long name is cut off, never whether the KOR applies.
          <span className="flex justify-end gap-1 max-[19rem]:flex-wrap max-[19rem]:justify-start">
            <span className={ONE_LINE}>{tradeName?.displayName ?? t("cashflow.noTradeName")}</span>
            <span className="shrink-0">{`· ${t(values.isKor ? "cashflow.withKor" : "cashflow.withoutKor")}`}</span>
          </span>
        }
      >
        <div className="grid items-start gap-4 sm:grid-cols-2">
          <div>
            <Field label={t("cashflow.sender")} hint={tradeName ? undefined : t("cashflow.senderHint")}>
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
          </div>
          <div className="space-y-1.5">
            <p id={korId} className="text-fin-meta font-medium text-fin-muted">
              {t("KOR (Kleineondernemersregeling)")}
            </p>
            <div className="flex min-h-12 items-center gap-3">
              <Switch checked={values.isKor} onCheckedChange={(isKor) => set({ isKor })} aria-labelledby={korId} />
              <span className="text-sm font-medium text-fin-fg">{t(values.isKor ? "Van toepassing" : "Niet van toepassing")}</span>
            </div>
            <p role="status" className={cn("text-fin-meta", gaps.has("cashflow.missing.kor") ? "text-fin-danger" : "text-fin-muted")}>
              {values.isKor ? korHint(form.preview) : t("cashflow.vatPerLine", { rate: String(DEFAULT_VAT_RATE) })}
            </p>
          </div>
        </div>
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
