"use client";

import { Mail } from "lucide-react";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import { PRIMARY_BUTTON, SECONDARY_BUTTON } from "../../styles";

/** The total with what can be done with the invoice, always in view. Saving is the submit button of the form. */
export function SaveBar({ total, isDraft, saving, error, onMail }: {
  total: number;
  isDraft: boolean;
  saving: boolean;
  error: string;
  onMail: () => void;
}) {
  const saveButton = (
    <Button
      type="submit"
      variant={isDraft ? "outline" : "default"}
      disabled={saving}
      className={cn(isDraft ? SECONDARY_BUTTON : PRIMARY_BUTTON, "max-sm:px-4")}
    >
      {isDraft ? (
        <>
          <span aria-hidden="true" className="sm:hidden">
            {t("Opslaan")}
          </span>
          <span className="max-sm:sr-only">{t("Opslaan als concept")}</span>
        </>
      ) : (
        t("Opslaan")
      )}
    </Button>
  );
  const mailButton = isDraft ? (
    <Button type="button" disabled={saving} onClick={onMail} className={cn(PRIMARY_BUTTON, "max-sm:px-4 max-sm:[&>svg]:hidden")}>
      <Mail aria-hidden="true" />
      {t("Versturen")}
    </Button>
  ) : (
    <Button
      type="button"
      variant="outline"
      disabled={saving}
      onClick={onMail}
      title={t("cashflow.saveAndMail")}
      className={cn(SECONDARY_BUTTON, "max-sm:size-11 max-sm:px-0")}
    >
      <Mail aria-hidden="true" />
      <span className="max-sm:sr-only">{t("cashflow.saveAndMail")}</span>
    </Button>
  );
  return (
    <div className="sticky bottom-0 z-20 -mx-4 mt-auto space-y-3 rounded-t-fin-sheet bg-fin-glass px-4 pt-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] shadow-fin-nav backdrop-blur-[14px] sm:-mx-6 sm:px-6">
      <InlineAlert>{error}</InlineAlert>
      <div className="flex flex-wrap items-center justify-end gap-2">
        <p className="mr-auto min-w-0" aria-live="polite">
          <span className="block text-fin-meta font-medium text-fin-muted">{t(saving ? "Bezig met opslaan..." : "Totaal")}</span>
          <span className="fin-num block text-lg leading-tight whitespace-nowrap text-fin-strong">{formatEuro(total)}</span>
        </p>
        {isDraft ? (
          <>
            {saveButton}
            {mailButton}
          </>
        ) : (
          <>
            {mailButton}
            {saveButton}
          </>
        )}
      </div>
    </div>
  );
}
