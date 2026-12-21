"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { t } from "@/lib/lang";
import { memberTitle, topicMembers } from "./page-helpers";
import { useStore } from "./store-context";
import { ContextDot } from "./ui";

export function TopicView({ id }: { id: string }) {
  const store = useStore();
  const topic = store.get(id);
  const stored = topic?.type === "topic" ? topic.data.name : "";
  const [name, setName] = useState(stored);
  const [seen, setSeen] = useState(stored);
  const members = useMemo(() => topicMembers(store.items.values(), id), [store.items, id]);

  if (seen !== stored) {
    setSeen(stored);
    setName(stored);
  }

  if (!store.ready) return <p className="p-4 text-sm text-muted-foreground">{t("notes.loading")}</p>;
  if (!topic || topic.type !== "topic") return <p className="p-4 text-sm">{t("notes.topic.notFound")}</p>;

  const save = () => {
    const next = name.trim();
    if (!next) setName(topic.data.name);
    else if (next !== topic.data.name) store.update(topic, { data: { name: next } });
  };

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href="/notes?screen=spaces" aria-label={t("notes.topic.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="sr-only">{topic.data.name}</h1>
        <input
          value={name}
          onChange={(e) => setName(e.target.value)}
          onBlur={save}
          onKeyDown={(e) => e.key === "Enter" && e.currentTarget.blur()}
          aria-label={t("notes.topic.name")}
          className="min-h-11 min-w-0 flex-1 rounded-lg bg-transparent px-2 font-display text-xl hover:bg-foreground/[0.04] focus:bg-card"
        />
      </header>
      {members.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.topic.empty")}</p> : null}
      <ul className="flex flex-col gap-1">
        {members.map((m) => {
          const projectId = m.type === "page" ? m.data.projectId : m.data.home?.type === "project" ? m.data.home.id : null;
          const project = projectId ? store.get(projectId) : undefined;
          const href = m.type === "page" ? `/notes/page/${m.id}` : projectId ? `/notes/project/${projectId}` : "/notes";
          return (
            <li key={m.id}>
              <Link href={href} className="flex min-h-11 items-center gap-2 rounded-xl bg-card px-3 py-2 text-sm focus-visible:outline-2 focus-visible:outline-brand">
                <ContextDot context={m.context} />
                <span className="min-w-0 flex-1 truncate">{memberTitle(m)}</span>
                {project?.type === "project" ? <span className="hidden truncate text-xs text-muted-foreground sm:inline">{project.data.name}</span> : null}
                <span className="text-xs text-muted-foreground">{m.type === "page" ? t("notes.topic.page") : t("notes.topic.entry")}</span>
                <span className="text-xs text-muted-foreground tabular-nums">{new Date(m.createdAt).toLocaleDateString("nl-NL")}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
