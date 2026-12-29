"use client";

import { Button } from "@/components/ui/button";
import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "../form-window";
import { PRIMARY_BUTTON, SECONDARY_BUTTON } from "../styles";
import { invoiceWarnings } from "./invoice-warnings";
import { type FilledElsewhere, MissingList } from "./missing-list";

/** Comes before something that is meant for a complete invoice. It can be done anyway, or after filling in what is missing. */
export function IncompleteWindow({ invoice, label, anywayLabel, onProceed, onClose, onEdit, onFilled, ...elsewhere }: {
  invoice: CashflowInvoiceFull;
  label: string;
  /** What the button says for as long as something is missing. */
  anywayLabel: string;
  onProceed: () => void;
  onClose: () => void;
  onEdit?: () => void;
  onFilled: (invoice: CashflowInvoiceFull) => void;
} & FilledElsewhere) {
  const warnings = invoiceWarnings(invoice);
  const isComplete = warnings.length === 0;
  return (
    <InfoWindow
      title={t(isComplete ? "cashflow.completeTitle" : "cashflow.incompleteTitle")}
      subtitle={invoice.invoiceNumber}
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" className={SECONDARY_BUTTON} onClick={onClose}>
            {t("Annuleren")}
          </Button>
          <Button
            variant={isComplete ? "default" : "outline"}
            className={cn(isComplete ? PRIMARY_BUTTON : SECONDARY_BUTTON, "flex-1")}
            onClick={onProceed}
          >
            {t(isComplete ? label : anywayLabel)}
          </Button>
        </>
      }
    >
      {isComplete && <p className="text-fin-body text-fin-subtle">{t("cashflow.completeText")}</p>}
      <MissingList warnings={warnings} invoice={invoice} onEdit={onEdit} onFilled={onFilled} {...elsewhere} />
    </InfoWindow>
  );
}
