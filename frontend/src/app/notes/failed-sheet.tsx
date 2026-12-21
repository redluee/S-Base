"use client";

import { AlertTriangle } from "lucide-react";
import { useState } from "react";
import { itemTitle } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { Sheet } from "./sheet";
import { changeToItem } from "./engine/notes-failed";
import { useStore } from "./store-context";
import { focusRing } from "./ui";
import type { FailedChange } from "./store-types";

const action = `min-h-11 rounded-lg px-3 text-sm hover:bg-foreground/[0.08] ${focusRing}`;

export function FailedButton({ onOpen }: { onOpen: () => void }) {
  const { failedCount } = useStore();
  if (failedCount === 0) return null;
  return (
    <button
      type="button"
      onClick={onOpen}
      aria-label={t("notes.failed.open", { count: String(failedCount) })}
      className="inline-flex min-h-11 min-w-11 items-center justify-center gap-1 rounded-lg px-2 text-xs text-[#ff9f1c] hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
    >
      <AlertTriangle className="size-3.5" aria-hidden="true" />
      {failedCount}
    </button>
  );
}

function shortText(entry: FailedChange): string {
  const text = itemTitle(changeToItem(entry.change, undefined, entry.change.baseRevision, entry.failedAt)).trim();
  return text.length > 80 ? `${text.slice(0, 80)}…` : text || t("notes.failed.untitled");
}

export function FailedSheet({ onClose }: { onClose: () => void }) {
  const store = useStore();
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const run = async (id: string, fn: (id: string) => Promise<void>) => {
    setBusy(id);
    setError(null);
    try {
      await fn(id);
    } catch {
      setError(id);
    } finally {
      setBusy(null);
    }
  };

  return (
    <Sheet title={t("notes.failed.title")} onClose={onClose} className="md:max-w-xl">
        <p className="mb-3 text-xs text-muted-foreground">{t("notes.failed.intro")}</p>
        {store.failed.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.failed.empty")}</p> : null}
        <ul className="flex flex-col gap-2">
          {store.failed.map((entry) => {
            const id = entry.change.id;
            return (
              <li key={id} className="flex flex-col gap-1 rounded-xl bg-card p-3">
                <p className="text-xs text-muted-foreground">{t(`notes.failed.type.${entry.change.type}`)}</p>
                <p className="text-sm break-words">{shortText(entry)}</p>
                <p className="text-xs text-[#ff9f1c]">{t(entry.error)}</p>
                {error === id ? <p className="text-xs text-[#ff4757]">{t("notes.failed.actionFailed")}</p> : null}
                <div className="mt-1 flex justify-end gap-1">
                  <button type="button" disabled={busy === id} onClick={() => run(id, store.discardFailed)} className={`${action} text-muted-foreground`}>
                    {t("notes.failed.discard")}
                  </button>
                  <button type="button" disabled={busy === id} onClick={() => run(id, store.retryFailed)} className={`${action} text-brand`}>
                    {t("notes.failed.retry")}
                  </button>
                </div>
              </li>
            );
          })}
        </ul>
    </Sheet>
  );
}
