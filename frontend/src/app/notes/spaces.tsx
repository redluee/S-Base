"use client";

import { Archive, Trash2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { NOTES_CONTEXTS } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { NamedSection } from "./spaces-named";
import { type ContextFilter, spaceRows } from "./spaces-helpers";
import { SpacesProjects } from "./spaces-projects";
import { useStore } from "./store-context";
import { ToTryList } from "./to-try-list";
import { Chip, Toast, type ToastState } from "./ui";

export function Spaces() {
  const store = useStore();
  const [filter, setFilter] = useState<ContextFilter>(null);
  const [toast, setToast] = useState<ToastState | null>(null);
  const context = filter ?? store.lastContext;
  const rows = (type: "person" | "list" | "page" | "topic") => spaceRows(store.items.values(), type, filter);

  return (
    <div className="flex flex-col gap-6">
      <div role="group" aria-label={t("notes.spaces.filter")} className="-mx-1 flex gap-2 overflow-x-auto px-1">
        <Chip active={filter === null} onClick={() => setFilter(null)}>
          {t("notes.spaces.all")}
        </Chip>
        {NOTES_CONTEXTS.map((c) => (
          <Chip key={c} active={filter === c} onClick={() => setFilter(c)}>
            {t(`notes.context.${c}`)}
          </Chip>
        ))}
      </div>
      <SpacesProjects filter={filter} />
      <NamedSection
        title={t("notes.spaces.lists")}
        placeholder={t("notes.spaces.newList")}
        hrefBase="/notes/list"
        rows={rows("list")}
        onCreate={(name) => store.create({ type: "list", context, data: { name, kind: "other" } })}
      />
      <NamedSection
        title={t("notes.spaces.people")}
        placeholder={t("notes.spaces.newPerson")}
        hrefBase="/notes/person"
        rows={rows("person")}
        onCreate={(name) =>
          store.create({
            type: "person",
            context,
            data: { name, howKnown: "", birthday: null, contact: "", notes: "", contexts: context ? [context] : [] },
          })
        }
      />
      <NamedSection
        title={t("notes.spaces.pages")}
        placeholder={t("notes.spaces.newPage")}
        hrefBase="/notes/page"
        rows={rows("page")}
        onCreate={(title) => store.create({ type: "page", context, data: { title, body: "", projectId: null, topics: [] } })}
      />
      <NamedSection
        title={t("notes.spaces.topics")}
        placeholder={t("notes.spaces.newTopic")}
        hrefBase="/notes/topic"
        rows={rows("topic")}
        onCreate={(name) => store.create({ type: "topic", context, data: { name } })}
      />
      <ToTryList onToast={setToast} />
      <nav className="flex flex-wrap gap-2 text-sm text-muted-foreground">
        <Link href="/notes/archive" className="inline-flex min-h-11 items-center gap-1.5 rounded-lg px-3 hover:bg-foreground/[0.06] hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand">
          <Archive className="size-4" aria-hidden="true" />
          {t("notes.trash.archiveLink")}
        </Link>
        <Link href="/notes/trash" className="inline-flex min-h-11 items-center gap-1.5 rounded-lg px-3 hover:bg-foreground/[0.06] hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand">
          <Trash2 className="size-4" aria-hidden="true" />
          {t("notes.trash.trashLink")}
        </Link>
      </nav>
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  );
}
