"use client";

import { ArrowLeft, Copy } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { copyPage, toggleId } from "./page-helpers";
import { PageVersions } from "./page-versions";
import { useStore } from "./store-context";
import { Chip, copyForAi, SectionTitle, Toast, type ToastState } from "./ui";

const field = "min-h-11 w-full rounded-lg border border-border bg-card px-3 text-sm";
const SAVE_DELAY_MS = 800;

type Page = NotesItemOf<"page">;

export function PageView({ id }: { id: string }) {
  const store = useStore();
  const page = store.get(id);
  const [toast, setToast] = useState<ToastState | null>(null);
  const [restores, setRestores] = useState(0);

  if (!store.ready) return <p className="p-4 text-sm text-muted-foreground">{t("notes.loading")}</p>;
  if (!page || page.type !== "page") return <p className="p-4 text-sm">{t("notes.page.notFound")}</p>;

  const project = page.data.projectId ? store.get(page.data.projectId) : undefined;
  const projectName = project?.type === "project" ? project.data.name : null;
  const topicNames = page.data.topics.flatMap((topicId) => {
    const topic = store.get(topicId);
    return topic?.type === "topic" ? [topic.data.name] : [];
  });
  const back = page.data.projectId ? `/notes/project/${page.data.projectId}` : "/notes?screen=spaces";

  return (
    <main className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href={back} aria-label={t("notes.page.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06]">
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="min-w-0 flex-1 truncate font-display text-xl">{page.data.title || t("notes.page.untitled")}</h1>
        <button
          type="button"
          onClick={() => copyForAi(copyPage(page, projectName, topicNames), setToast)}
          className="inline-flex min-h-11 items-center gap-1.5 rounded-lg bg-foreground/[0.08] px-3 text-sm"
        >
          <Copy className="size-4" aria-hidden="true" />
          {t("notes.page.copy")}
        </button>
      </header>
      <PageEditor key={`${page.id}:${restores}`} page={page} />
      <PageVersions
        store={store}
        pageId={page.id}
        revision={page.revision}
        current={page.data}
        onRestore={(data) => {
          store.update(page, { data });
          setRestores((n) => n + 1);
          setToast({ message: t("notes.page.restored") });
        }}
      />
      <Toast toast={toast} onClose={() => setToast(null)} />
    </main>
  );
}

function PageEditor({ page }: { page: Page }) {
  const store = useStore();
  const [title, setTitle] = useState(page.data.title);
  const [body, setBody] = useState(page.data.body);
  const latest = useRef({ page, title, body });

  const dirty = (page: Page, nextTitle: string, nextBody: string) => nextTitle !== page.data.title || nextBody !== page.data.body;
  const save = () => {
    const { page: current, title: nextTitle, body: nextBody } = latest.current;
    if (dirty(current, nextTitle, nextBody)) store.update(current, { data: { title: nextTitle, body: nextBody } });
  };

  useEffect(() => {
    latest.current = { page, title, body };
    if (!dirty(page, title, body)) return;
    const timer = window.setTimeout(save, SAVE_DELAY_MS);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, title, body]);

  useEffect(
    () => () => {
      const { page: current, title: nextTitle, body: nextBody } = latest.current;
      if (dirty(current, nextTitle, nextBody)) store.update(current, { data: { title: nextTitle, body: nextBody } });
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );

  const projects = store.ofType("project").filter((p) => p.archivedAt === null && p.deletedAt === null);
  const topics = store.ofType("topic").filter((x) => x.deletedAt === null);

  return (
    <section className="grid gap-3 rounded-xl bg-card p-4 md:grid-cols-2">
      <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
        {t("notes.page.title")}
        <input
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          onBlur={save}
          className={field}
        />
      </label>
      <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
        {t("notes.page.body")}
        <textarea
          value={body}
          onChange={(e) => setBody(e.target.value)}
          onBlur={save}
          rows={14}
          className={`${field} py-2 font-mono`}
        />
      </label>
      <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
        {t("notes.page.project")}
        <select value={page.data.projectId ?? ""} onChange={(e) => store.update(page, { data: { projectId: e.target.value || null } })} className={field}>
          <option value="">{t("notes.page.noProject")}</option>
          {projects.map((p) => (
            <option key={p.id} value={p.id}>
              {p.data.name}
            </option>
          ))}
        </select>
      </label>
      <div className="flex flex-col gap-1 md:col-span-2">
        <SectionTitle>{t("notes.page.topics")}</SectionTitle>
        {topics.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.page.noTopics")}</p> : null}
        <div className="flex flex-wrap gap-2">
          {topics.map((topic) => (
            <Chip key={topic.id} active={page.data.topics.includes(topic.id)} onClick={() => store.update(page, { data: { topics: toggleId(page.data.topics, topic.id) } })}>
              {topic.data.name}
            </Chip>
          ))}
        </div>
      </div>
    </section>
  );
}
