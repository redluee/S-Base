"use client";

import { useEffect, useState } from "react";
import { itemBody, itemTitle } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import { t } from "@/lib/lang";
import { Sheet } from "./sheet";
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
    <Sheet title={t("notes.conflict.title")} onClose={onClose} className="md:max-w-2xl">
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
                className="mt-auto min-h-11 rounded-lg bg-foreground/[0.08] text-sm hover:bg-foreground/[0.12] focus-visible:outline-2 focus-visible:outline-brand"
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
    </Sheet>
  );
}
