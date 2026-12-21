"use client";

import { useMemo, useState } from "react";
import { t } from "@/lib/lang";
import { NotesProvider } from "../client";
import { useStore } from "../store-context";
import { archivedGroups, titleOf } from "../trash-helpers";
import { rowButton, TrashPage } from "../trash-ui";
import { ContextDot, SectionTitle, Toast, type ToastState } from "../ui";

export function ArchiveClient({ userId }: { userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <ArchiveView />
    </NotesProvider>
  );
}

function ArchiveView() {
  const store = useStore();
  const [toast, setToast] = useState<ToastState | null>(null);
  const groups = useMemo(() => archivedGroups(store.items.values()), [store.items]);

  return (
    <TrashPage title={t("notes.trash.archiveTitle")} hint={t("notes.trash.archiveHint")}>
      {!store.ready ? <p className="text-sm text-muted-foreground">{t("notes.loading")}</p> : null}
      {store.ready && groups.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.trash.archiveEmpty")}</p> : null}
      {groups.map((group) => (
        <section key={group.type}>
          <SectionTitle>{t(`notes.type.${group.type}`)}</SectionTitle>
          <ul className="flex flex-col gap-1">
            {group.items.map((item) => (
              <li key={item.id} className="flex min-h-11 items-center gap-2 rounded-xl bg-card py-1 pr-1 pl-3 text-sm">
                <ContextDot context={item.context} />
                <span className="min-w-0 flex-1 truncate">{titleOf(item, t("notes.spaces.untitled"))}</span>
                <button
                  type="button"
                  className={rowButton}
                  onClick={() => {
                    store.unarchive(item);
                    setToast({ message: t("notes.trash.unarchived"), undo: () => store.archive(item) });
                  }}
                >
                  {t("notes.trash.unarchive")}
                </button>
              </li>
            ))}
          </ul>
        </section>
      ))}
      <Toast toast={toast} onClose={() => setToast(null)} />
    </TrashPage>
  );
}
