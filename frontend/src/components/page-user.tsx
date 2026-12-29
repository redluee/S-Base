"use client";

import { useEffect, useSyncExternalStore } from "react";
import { onPageUserChange, pageUserChanged, setPageUser } from "@/lib/api/page-user";
import { t } from "@/lib/lang";

/** Tells the API client who this page is for. Render it before the content, so it runs before the first request. */
export function PageUser({ id }: { id: number }) {
  const changed = useSyncExternalStore(onPageUserChange, pageUserChanged, () => false);

  useEffect(() => setPageUser(id), [id]);

  if (!changed) return null;
  return (
    <div
      role="alert"
      className="fixed inset-x-4 top-4 z-[140] mx-auto flex max-w-md flex-col gap-3 rounded-lg border border-amber-500/40 bg-card p-4"
    >
      <p className="text-sm text-foreground">{t("auth.userChangedNotice")}</p>
      <button
        type="button"
        onClick={() => window.location.reload()}
        className="min-h-11 self-start rounded-md bg-brand px-4 text-sm font-semibold text-zinc-900"
      >
        {t("common.reloadPage")}
      </button>
    </div>
  );
}
