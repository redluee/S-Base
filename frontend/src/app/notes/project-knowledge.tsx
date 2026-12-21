"use client";

import { Pin } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo } from "react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { projectPages } from "./knowledge-helpers";
import { pickUp } from "./project-helpers";
import { useStore } from "./store-context";
import { SectionTitle } from "./ui";

export function ProjectKnowledge({ project }: { project: NotesItemOf<"project"> }) {
  const store = useStore();
  const router = useRouter();
  const pages = useMemo(() => projectPages(store.items.values(), project.id), [store.items, project.id]);
  const pinned = useMemo(() => pickUp(store.items, project.id).pinned, [store.items, project.id]);

  const create = () => {
    const created = store.create({
      type: "page",
      context: project.context,
      subcategory: project.subcategory,
      private: project.private,
      data: { title: "", body: "", projectId: project.id, topics: [] },
    });
    router.push(`/notes/page/${created.id}`);
  };

  return (
    <section className="flex flex-col gap-2">
      <div className="flex items-center gap-2">
        <h2 className="flex-1 text-xs font-medium tracking-wide text-muted-foreground uppercase">{t("notes.knowledge.title")}</h2>
        <button type="button" onClick={create} className="min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.knowledge.newPage")}
        </button>
      </div>
      {pinned.length === 0 && pages.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.knowledge.empty")}</p> : null}
      {pinned.length > 0 ? (
        <div className="flex flex-col gap-1">
          <SectionTitle>{t("notes.knowledge.pinned")}</SectionTitle>
          {pinned.map((e) => (
            <p key={e.id} className="flex min-h-11 items-center gap-2 rounded-xl bg-card px-3 text-sm">
              <Pin className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
              <span className="truncate">{e.data.text.split("\n")[0]}</span>
            </p>
          ))}
        </div>
      ) : null}
      {pages.length > 0 ? (
        <div className="flex flex-col gap-1">
          <SectionTitle>{t("notes.knowledge.pages")}</SectionTitle>
          {pages.map((p) => (
            <Link key={p.id} href={`/notes/page/${p.id}`} className="flex min-h-11 items-center rounded-xl bg-card px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
              <span className="truncate">{p.data.title || t("notes.page.untitled")}</span>
            </Link>
          ))}
        </div>
      ) : null}
    </section>
  );
}
