"use client";

import { useEffect, useState } from "react";
import type { PageData } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import { t } from "@/lib/lang";
import { isSamePage, pageVersions, versionPageData } from "./page-helpers";
import type { NotesStore } from "./store-types";
import { EmptyState, SectionTitle } from "./ui";

interface Props {
  store: NotesStore;
  pageId: string;
  revision: number;
  current: PageData;
  onRestore: (data: PageData) => void;
}

export function PageVersions({ store, pageId, revision, current, onRestore }: Props) {
  const [versions, setVersions] = useState<NotesVersion[]>([]);
  const [viewing, setViewing] = useState<NotesVersion | null>(null);
  const { versions: load } = store;

  useEffect(() => {
    let live = true;
    load(pageId)
      .then((list) => live && setVersions(pageVersions(list)))
      .catch(() => live && setVersions([]));
    return () => {
      live = false;
    };
  }, [load, pageId, revision]);

  const shown = viewing ? versionPageData(viewing) : null;

  return (
    <section className="flex flex-col gap-2">
      <SectionTitle>{t("notes.page.versions")}</SectionTitle>
      {viewing && shown ? (
        <div className="flex flex-col gap-2 rounded-xl bg-card p-4 text-sm">
          <p className="text-xs text-muted-foreground">{t("notes.page.viewing", { n: String(viewing.revision) })}</p>
          <h3 className="font-medium">{shown.title || t("notes.page.untitled")}</h3>
          <pre className="font-sans whitespace-pre-wrap">{shown.body}</pre>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={isSamePage(shown, current)}
              onClick={() => {
                onRestore(shown);
                setViewing(null);
              }}
              className="min-h-11 rounded-lg bg-brand px-4 text-sm font-medium text-black disabled:opacity-40 focus-visible:outline-2 focus-visible:outline-brand"
            >
              {t("notes.page.restore")}
            </button>
            <button type="button" onClick={() => setViewing(null)} className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
              {t("notes.page.closeVersion")}
            </button>
          </div>
        </div>
      ) : null}
      {versions.length === 0 ? <EmptyState>{t("notes.page.noVersions")}</EmptyState> : null}
      <ul className="flex flex-col gap-1">
        {versions.map((v) => (
          <li key={v.revision}>
            <button
              type="button"
              aria-pressed={viewing?.revision === v.revision}
              onClick={() => setViewing(v.revision === viewing?.revision ? null : v)}
              className="flex min-h-11 w-full items-center gap-2 rounded-xl bg-card px-3 text-left text-sm focus-visible:outline-2 focus-visible:outline-brand"
            >
              <span className="flex-1">
                {t("notes.page.version", { n: String(v.revision) })}
                {v.revision === revision ? <span className="ml-2 text-xs text-brand">{t("notes.page.current")}</span> : null}
                {v.conflict ? <span className="ml-2 text-xs text-[#ff9f1c]">{t("notes.page.conflictMark")}</span> : null}
              </span>
              <span className="text-xs text-muted-foreground tabular-nums">{new Date(v.createdAt).toLocaleString("nl-NL")}</span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
