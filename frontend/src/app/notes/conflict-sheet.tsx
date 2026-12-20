"use client";

import { useEffect, useState } from "react";
import { itemBody, itemTitle } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import { t } from "@/lib/lang";
import { useStore } from "./store-context";

export function ConflictSheet({ id, onClose }: { id: string; onClose: () => void }) {
  const store = useStore();
  const [versions, setVersions] = useState<NotesVersion[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let live = true;
    store.versions(id).then(
      (list) => live && setVersions(list.filter((v) => v.conflict).length >= 2 ? list.filter((v) => v.conflict) : list.slice(-2)),
      () => live && setFailed(true),
    );
    return () => {
      live = false;
    };
  }, [id, store]);

  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/70 md:items-center md:justify-center" role="dialog" aria-modal="true" aria-label={t("notes.conflict.title")}>
      <div className="max-h-[85vh] w-full overflow-y-auto rounded-t-2xl border border-border bg-background p-4 pb-[calc(16px+env(safe-area-inset-bottom))] md:max-w-2xl md:rounded-2xl">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-medium">{t("notes.conflict.title")}</h2>
          <button type="button" onClick={onClose} className="min-h-11 px-3 text-sm text-muted-foreground">
            {t("notes.close")}
          </button>
        </div>
        {failed ? <p className="text-sm">{t("notes.conflict.failed")}</p> : null}
        {!versions && !failed ? <p className="text-sm text-muted-foreground">{t("notes.conflict.loading")}</p> : null}
        <div className="grid gap-3 md:grid-cols-2">
          {versions?.map((v) => (
            <div key={v.revision} className="flex flex-col gap-2 rounded-xl bg-card p-3">
              <p className="text-xs text-muted-foreground">
                {t("notes.conflict.revision", { revision: String(v.revision) })} ·{" "}
                {new Date(v.createdAt).toLocaleString("nl-NL")}
              </p>
              <p className="font-medium">{itemTitle(v.item)}</p>
              <p className="text-sm whitespace-pre-wrap">{itemBody(v.item)}</p>
              <button
                type="button"
                className="mt-auto min-h-11 rounded-lg bg-foreground/[0.08] text-sm hover:bg-foreground/[0.12]"
                onClick={async () => {
                  await store.resolveConflict(id, v.revision);
                  onClose();
                }}
              >
                {t("notes.conflict.pick")}
              </button>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
