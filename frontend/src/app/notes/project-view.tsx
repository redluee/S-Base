"use client";

import { ArrowLeft, Circle, CircleCheck } from "lucide-react";
import Link from "next/link";
import { Fragment, useEffect, useMemo, useState, useSyncExternalStore } from "react";
import { t } from "@/lib/lang";
import { ConflictSheet } from "./conflict-sheet";
import { copyPickUp, copyProject } from "./copy-for-ai";
import { EntryActions, EntryBody } from "./entry-row";
import { agoParts, appendPosition, foldOlder, pickUp, projectEntries, projectTasks, sinceVisitIndex } from "./project-helpers";
import { ProjectDeliverables } from "./project-deliverables";
import { ProjectKnowledge } from "./project-knowledge";
import { ProjectMeetings } from "./project-meetings";
import { ProjectQuestions } from "./project-questions";
import { readStored, subscribeNothing, writeStored } from "./screen-state";
import { useStore } from "./store-context";
import { ContextDot, copyForAi, SectionTitle, Toast, type ToastState } from "./ui";

const visitKey = (id: string) => `notes.visit.${id}`;

const firstRead = new Map<string, number | null>();

function readVisit(id: string): number | null {
  if (!firstRead.has(id)) {
    const value = Number(readStored(visitKey(id)));
    firstRead.set(id, value > 0 ? value : null);
  }
  return firstRead.get(id) ?? null;
}

const ago = (at: number) => {
  const { key, n } = agoParts(at);
  return t(key, { n: String(n) });
};

export function ProjectView({ id }: { id: string }) {
  const store = useStore();
  const project = store.get(id);
  const lastVisit = useSyncExternalStore(subscribeNothing, () => readVisit(id), () => null);
  const [toast, setToast] = useState<ToastState | null>(null);
  const [conflict, setConflict] = useState<string | null>(null);
  const [title, setTitle] = useState("");

  useEffect(() => {
    readVisit(id);
    writeStored(visitKey(id), String(Date.now()));
  }, [id]);

  const card = useMemo(() => pickUp(store.items, id), [store.items, id]);
  const entries = useMemo(() => projectEntries(store.items.values(), id), [store.items, id]);
  const tasks = useMemo(() => projectTasks(store.items.values(), id), [store.items, id]);
  const marker = sinceVisitIndex(entries, lastVisit);

  if (!store.ready) return <p className="p-4 text-sm text-muted-foreground">{t("notes.loading")}</p>;
  if (!project || project.type !== "project") return <p className="p-4 text-sm">{t("notes.project.notFound")}</p>;

  const addTask = () => {
    if (!title.trim()) return;
    store.create({
      type: "task",
      context: project.context,
      subcategory: project.subcategory,
      private: project.private,
      data: { title: title.trim(), notes: "", projectId: id, position: appendPosition(tasks), dueDate: null, doneAt: null, sourceEntryId: null, sourceMeetingId: null },
    });
    setTitle("");
  };

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href="/notes?screen=spaces" aria-label={t("notes.project.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <ArrowLeft className="size-5" />
        </Link>
        <ContextDot context={project.context} />
        <h1 className="min-w-0 flex-1 font-display text-xl">{project.data.name}</h1>
        <button
          type="button"
          onClick={() => void copyForAi(copyProject(project, store.items, Date.now()), setToast)}
          className="min-h-11 rounded-lg px-3 text-sm text-muted-foreground hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
        >
          {t("notes.ai.copyProject")}
        </button>
      </header>
      {project.data.goal ? <p className="text-sm text-muted-foreground">{project.data.goal}</p> : null}

      <section className="grid gap-3 rounded-xl bg-card p-4 text-sm md:grid-cols-2">
        <div>
          <SectionTitle>{t("notes.project.next")}</SectionTitle>
          {card.next ? (
            <p>
              {card.next.data.title}{" "}
              <span className="text-xs text-muted-foreground">{t("notes.project.written", { ago: ago(card.next.createdAt) })}</span>
            </p>
          ) : (
            <p className="text-muted-foreground">{t("notes.project.noNext")}</p>
          )}
        </div>
        <div>
          <SectionTitle>{t("notes.project.lastEntry")}</SectionTitle>
          {card.lastEntry ? (
            <p className="truncate">
              <span className="text-xs text-muted-foreground">{ago(card.lastEntry.createdAt)} · </span>
              {card.lastEntry.data.text.split("\n")[0]}
            </p>
          ) : (
            <p className="text-muted-foreground">{t("notes.project.noEntries")}</p>
          )}
        </div>
        <p>
          {t("notes.project.openTasks")}: <span className="tabular-nums">{card.openTasks}</span> · {t("notes.project.openQuestions")}:{" "}
          <span className="tabular-nums">{card.openQuestions}</span>
        </p>
        <div className="md:col-span-2">
          <button
            type="button"
            onClick={() => void copyForAi(copyPickUp(project, card, Date.now()), setToast)}
            className="min-h-11 rounded-lg bg-foreground/[0.06] px-3 text-xs focus-visible:outline-2 focus-visible:outline-brand"
          >
            {t("notes.ai.copyPickUp")}
          </button>
        </div>
        {card.pinned.length > 0 ? (
          <div className="md:col-span-2">
            <SectionTitle>{t("notes.project.pinned")}</SectionTitle>
            <ul className="flex flex-col gap-1">
              {card.pinned.map((e) => (
                <li key={e.id} className="truncate">
                  {e.data.text.split("\n")[0]}
                </li>
              ))}
            </ul>
          </div>
        ) : null}
      </section>

      <section>
        <SectionTitle>{t("notes.project.tasks")}</SectionTitle>
        <ul className="flex flex-col gap-1">
          {tasks.map((task) => {
            const done = task.data.doneAt !== null;
            return (
              <li key={task.id} className="flex items-center gap-1 rounded-xl bg-card pr-3">
                <button
                  type="button"
                  aria-label={done ? t("notes.project.uncheck") : t("notes.project.check")}
                  onClick={() => store.update(task, { data: { doneAt: done ? null : Date.now() } })}
                  className="grid size-11 shrink-0 place-items-center focus-visible:outline-2 focus-visible:outline-brand"
                >
                  {done ? <CircleCheck className="size-5 text-brand" /> : <Circle className="size-5 text-muted-foreground" />}
                </button>
                <span className={done ? "text-sm text-muted-foreground line-through" : "text-sm"}>{task.data.title}</span>
              </li>
            );
          })}
        </ul>
        <form
          className="mt-2 flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            addTask();
          }}
        >
          <input value={title} onChange={(e) => setTitle(e.target.value)} placeholder={t("notes.project.addTask")} aria-label={t("notes.project.addTask")} className="min-h-11 flex-1 rounded-lg border border-border bg-card px-3 text-sm" />
          <button type="submit" className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
            {t("notes.project.add")}
          </button>
        </form>
      </section>

      <ProjectQuestions projectId={id} onToast={setToast} />
      <ProjectMeetings project={project} />
      <ProjectKnowledge project={project} />
      <ProjectDeliverables project={project} />

      <section className="flex flex-col gap-2">
        <SectionTitle>{t("notes.project.thread")}</SectionTitle>
        {foldOlder(entries).map(({ entry, folded }, index) => (
          <Fragment key={entry.id}>
            {index === marker ? (
              <p className="flex items-center gap-2 text-xs text-brand">
                <span className="h-px flex-1 bg-brand/40" />
                {t("notes.project.sinceVisit")}
                <span className="h-px flex-1 bg-brand/40" />
              </p>
            ) : null}
            <article className="flex items-start gap-2 rounded-xl bg-card p-3">
              <div className="min-w-0 flex-1">
                <EntryBody entry={entry} folded={folded} />
                <p className="mt-1 text-xs text-muted-foreground">{new Date(entry.createdAt).toLocaleString("nl-NL")}</p>
              </div>
              <EntryActions entry={entry} onToast={setToast} onConflict={setConflict} />
            </article>
          </Fragment>
        ))}
      </section>
      <Toast toast={toast} onClose={() => setToast(null)} />
      {conflict ? <ConflictSheet id={conflict} onClose={() => setConflict(null)} /> : null}
    </div>
  );
}
