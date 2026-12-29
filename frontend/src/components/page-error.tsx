"use client";

import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { STATUS_ACTION, StatusPage } from "@/components/status-page";
import { t } from "@/lib/lang";
import { useRetryWhenBack } from "@/lib/use-retry-when-back";

export interface PageErrorProps {
  error: unknown;
  retry: () => void;
}

/** Shown when a page cannot be made, for example while the server restarts after an update. */
export function PageError({ error, retry }: PageErrorProps) {
  const waiting = useRetryWhenBack(retry, error);
  const digest = error instanceof Error && "digest" in error ? String(error.digest) : "";
  return (
    <StatusPage
      title={waiting ? t("common.page.unreachable") : t("common.page.failed")}
      actions={
        <>
          <Button className={STATUS_ACTION} onClick={retry}>
            {t("common.page.retry")}
          </Button>
          {!waiting && (
            <ButtonLink variant="outline" className="h-11 px-5" href="/dashboard">
              {t("common.page.toDashboard")}
            </ButtonLink>
          )}
        </>
      }
    >
      <p role="status">{waiting ? t("common.page.unreachableHint") : t("common.page.failedHint")}</p>
      {digest && !waiting && <p className="text-xs">{t("common.page.errorCode", { code: digest })}</p>}
    </StatusPage>
  );
}
