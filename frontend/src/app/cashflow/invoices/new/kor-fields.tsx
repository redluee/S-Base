"use client";

import { DEFAULT_VAT_RATE } from "@backend/shared/cashflow";
import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { useId } from "react";
import { Switch } from "@/components/ui/switch";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { KOR_PLACE } from "../../business/kor-card";
import { Disclosure } from "../../disclosure";
import { KOR_LOOK } from "../../hues";
import { korHint } from "../../kor-text";
import { TEXT_BUTTON } from "../../styles";
import type { InvoiceForm } from "./use-invoice-form";

/** Whether this one invoice falls under the KOR. It starts as it is set for the whole business, which is a press away. */
export function KorFields({ form }: { form: InvoiceForm }) {
  const { values, set, gaps } = form;
  const labelId = useId();
  const isOver = gaps.has("cashflow.missing.kor");
  return (
    <Disclosure
      label={t("cashflow.vatAndKor")}
      look={KOR_LOOK}
      value={t(values.isKor ? "cashflow.kor.applies" : "cashflow.kor.vatOnLines")}
      attention={isOver ? t("cashflow.overKor") : undefined}
    >
      <div className="flex min-h-12 items-center justify-between gap-3">
        <span id={labelId} className="text-sm font-semibold text-fin-fg">
          {t("cashflow.kor.onThisInvoice")}
        </span>
        <Switch checked={values.isKor} onCheckedChange={(isKor) => set({ isKor })} aria-labelledby={labelId} />
      </div>
      <p role="status" className={cn("text-fin-meta", isOver ? "text-fin-danger" : "text-fin-muted")}>
        {values.isKor ? korHint(form.preview) : t("cashflow.vatPerLine", { rate: String(DEFAULT_VAT_RATE) })}
      </p>
      <Link href={KOR_PLACE} className={cn(TEXT_BUTTON, "-mb-2 -ml-3")}>
        {t("cashflow.kor.forBusiness")}
        <ChevronRight className="size-4" aria-hidden="true" />
      </Link>
    </Disclosure>
  );
}
