"use client";

import { type NotesItem, TRASH_DAYS } from "@backend/shared/notes";
import { useMemo, useState } from "react";
import { t } from "@/lib/lang";
import { NotesProvider } from "../client";
import { useStore } from "../store-context";
import { daysLeft, titleOf, trashedItems } from "../trash-helpers";
import { purgeErrorMessage, rowButton, TrashPage } from "../trash-ui";
import { ContextDot, Toast, type ToastState } from "../ui";

export function TrashClient({ userId }: { userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <TrashView />
    </NotesProvider>
  );
}

function daysLabel(item: NotesItem): string {
  const days = daysLeft(item);
  if (days <= 0) return t("notes.trash.today");
  return days === 1 ? t("notes.trash.dayLeft") : t("notes.trash.daysLeft", { count: String(days) });
}

function TrashView() {
  const store = useStore();
  const [toast, setToast] = useState<ToastState | null>(null);
  const [confirming, setConfirming] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const items = useMemo(() => trashedItems(store.items.values()), [store.items]);

  const purgeAll = async (targets: readonly NotesItem[], done: string) => {
    setBusy(true);
    try {
      for (const item of targets) await store.purge(item);
      setToast({ message: done });
    } catch (error) {
      setToast({ message: purgeErrorMessage(error) });
    } finally {
      setBusy(false);
      setConfirming(null);
    }
  };

  return (
    <TrashPage title={t("notes.trash.trashTitle")} hint={t("notes.trash.trashHint", { days: String(TRASH_DAYS) })}>
      {!store.ready ? <p className="text-sm text-muted-foreground">{t("notes.loading")}</p> : null}
      {store.ready && items.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.trash.trashEmpty")}</p> : null}
      <ul className="flex flex-col gap-1">
        {items.map((item) => (
          <li key={item.id} className="flex flex-col gap-1 rounded-xl bg-card py-1 pr-1 pl-3 text-sm sm:flex-row sm:items-center">
            <div className="flex min-h-11 min-w-0 flex-1 items-center gap-2">
              <ContextDot context={item.context} />
              <span className="min-w-0 flex-1 truncate">{titleOf(item, t("notes.spaces.untitled"))}</span>
              <span className="shrink-0 text-xs text-muted-foreground">
                {t(`notes.type.${item.type}`)} · {daysLabel(item)}
              </span>
            </div>
            {confirming === item.id ? (
              <div role="group" aria-label={t("notes.trash.purgeConfirm")} className="flex flex-wrap items-center justify-end gap-1">
                <span className="px-2 text-xs text-muted-foreground">{t("notes.trash.purgeConfirm")}</span>
                <button type="button" className={rowButton} onClick={() => setConfirming(null)}>
                  {t("notes.trash.cancel")}
                </button>
                <button
                  type="button"
                  disabled={busy}
                  className={`${rowButton} text-destructive`}
                  onClick={() => void purgeAll([item], t("notes.trash.purged"))}
                >
                  {t("notes.trash.purgeYes")}
                </button>
              </div>
            ) : (
              <div className="flex justify-end gap-1">
                <button
                  type="button"
                  className={rowButton}
                  onClick={() => {
                    store.restore(item);
                    setToast({ message: t("notes.trash.restored") });
                  }}
                >
                  {t("notes.trash.restore")}
                </button>
                <button type="button" className={`${rowButton} text-muted-foreground`} onClick={() => setConfirming(item.id)}>
                  {t("notes.trash.purge")}
                </button>
              </div>
            )}
          </li>
        ))}
      </ul>
      {items.length > 0 ? (
        confirming === "all" ? (
          <div role="group" className="flex flex-col gap-2 rounded-xl bg-card p-3 text-sm">
            <p>{t("notes.trash.emptyConfirm", { count: String(items.length) })}</p>
            <div className="flex justify-end gap-1">
              <button type="button" className={rowButton} onClick={() => setConfirming(null)}>
                {t("notes.trash.cancel")}
              </button>
              <button
                type="button"
                disabled={busy}
                className={`${rowButton} text-destructive`}
                onClick={() => void purgeAll(items, t("notes.trash.emptied"))}
              >
                {t("notes.trash.emptyYes")}
              </button>
            </div>
          </div>
        ) : (
          <button type="button" className={`${rowButton} self-start text-muted-foreground`} onClick={() => setConfirming("all")}>
            {t("notes.trash.empty")}
          </button>
        )
      ) : null}
      <Toast toast={toast} onClose={() => setToast(null)} />
    </TrashPage>
  );
}
