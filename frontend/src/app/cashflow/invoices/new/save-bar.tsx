"use client";

import { Mail } from "lucide-react";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import { PRIMARY_BUTTON, SECONDARY_BUTTON } from "../../styles";

/**
 * The total with saving and, for a draft, sending: always in view, at the bottom of a phone and next to the lines on a
 * desktop. Saving is the submit button of the form.
 */
export function SaveBar({ total, hasVat, isDraft, saving, error, onMail }: {
  total: number;
  hasVat: boolean;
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
      className={cn(isDraft ? SECONDARY_BUTTON : PRIMARY_BUTTON, "max-sm:px-4 xl:flex-1 xl:px-3")}
    >
      {isDraft ? (
        <>
          <span aria-hidden="true" className="sm:hidden">
            {t("cashflow.asDraft")}
          </span>
          <span className="max-sm:sr-only">{t("Opslaan als concept")}</span>
        </>
      ) : (
        t("Opslaan")
      )}
    </Button>
  );
  return (
    <div className="sticky bottom-0 z-20 -mx-4 mt-auto space-y-3 rounded-t-fin-sheet bg-fin-glass px-4 pt-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] shadow-fin-nav backdrop-blur-[14px] sm:-mx-6 sm:px-6 lg:mx-0 xl:static xl:mt-0 xl:rounded-fin-card xl:bg-fin-surface xl:p-5 xl:shadow-none xl:backdrop-blur-none">
      <InlineAlert>{error}</InlineAlert>
      <div className="flex flex-wrap items-center justify-end gap-2">
        <p className="mr-auto min-w-0 xl:mb-2 xl:basis-full" aria-live="polite">
          <span className="block text-fin-meta font-medium text-fin-muted">{t(saving ? "Bezig met opslaan..." : hasVat ? "cashflow.totalWithVat" : "Totaal")}</span>
          <span className="fin-num block text-lg leading-tight whitespace-nowrap text-fin-strong xl:text-fin-figure">{formatEuro(total)}</span>
        </p>
        {saveButton}
        {isDraft && (
          <Button type="button" disabled={saving} onClick={onMail} className={cn(PRIMARY_BUTTON, "max-sm:px-4 max-sm:[&>svg]:hidden xl:flex-1")}>
            <Mail aria-hidden="true" />
            {t("Versturen")}
          </Button>
        )}
      </div>
    </div>
  );
}
