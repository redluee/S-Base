"use client";

import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { t } from "@/lib/lang";
import { InfoWindow } from "./form-window";
import { PRIMARY_BUTTON, SECONDARY_BUTTON } from "./styles";

/** Why a client or trade name that is on invoices can not be deleted. */
export function InUseWindow({ title, text, invoicesHref, onClose }: {
  title: string;
  text: string;
  invoicesHref: string;
  onClose: () => void;
}) {
  return (
    <InfoWindow
      title={title}
      onClose={onClose}
      footer={
        <>
          <Button variant="outline" onClick={onClose} className={SECONDARY_BUTTON}>
            {t("Sluiten")}
          </Button>
          <ButtonLink href={invoicesHref} className={PRIMARY_BUTTON}>
            {t("cashflow.showInvoices")}
          </ButtonLink>
        </>
      }
    >
      <p className="text-sm text-pretty text-muted-foreground">{text}</p>
    </InfoWindow>
  );
}
