import type { Metadata } from "next";
import { ButtonLink } from "@/components/ui/button-link";
import { STATUS_ACTION, StatusPage } from "@/components/status-page";
import { t } from "@/lib/lang";

export const metadata: Metadata = { title: "Pagina niet gevonden — S-Base" };

export default function NotFound() {
  return (
    <StatusPage
      title={t("common.page.missing")}
      actions={
        <ButtonLink className={STATUS_ACTION} href="/dashboard">
          {t("common.page.toDashboard")}
        </ButtonLink>
      }
    >
      <p>{t("common.page.missingHint")}</p>
    </StatusPage>
  );
}
