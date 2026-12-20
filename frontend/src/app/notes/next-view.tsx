"use client";

import Link from "next/link";
import { useMemo, useState } from "react";
import { NOTES_CONTEXTS, type NotesContext } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { nextView } from "./project-helpers";
import { useStore } from "./store-context";
import { Chip, ContextDot, SectionTitle } from "./ui";

const rowClass = "flex min-h-11 items-center gap-2 rounded-xl bg-card px-3 py-2 text-sm hover:bg-foreground/[0.06]";

export function NextScreen() {
  const store = useStore();
  const [context, setContext] = useState<NotesContext>(store.lastContext ?? "college");
  const view = useMemo(() => nextView(store.items, context), [store.items, context]);
  const empty = !view.meeting && view.topTasks.length === 0 && view.stale.length === 0 && view.toTry.length === 0;

  return (
    <section className="flex flex-col gap-5">
      <div className="flex gap-2 overflow-x-auto pb-1" role="group" aria-label={t("notes.capture.context")}>
        {NOTES_CONTEXTS.map((c) => (
          <Chip
            key={c}
            active={c === context}
            onClick={() => {
              setContext(c);
              store.setLastContext(c);
            }}
          >
            <ContextDot context={c} />
            {t(`notes.context.${c}`)}
          </Chip>
        ))}
      </div>
      {empty ? <p className="py-12 text-center text-sm text-muted-foreground">{t("notes.next.empty")}</p> : null}
      {view.meeting ? (
        <div>
          <SectionTitle>{t("notes.next.meeting")}</SectionTitle>
          <div className="rounded-xl bg-card p-3 text-sm">
            <p className="font-medium">{view.meeting.data.title}</p>
            <p className="text-xs text-muted-foreground">
              {new Date(view.meeting.data.startsAt ?? "").toLocaleString("nl-NL")}
            </p>
            {view.meeting.data.preparation ? (
              <p className="mt-2 whitespace-pre-wrap">
                <span className="text-muted-foreground">{t("notes.next.preparation")}: </span>
                {view.meeting.data.preparation}
              </p>
            ) : null}
          </div>
        </div>
      ) : null}
      {view.topTasks.length > 0 ? (
        <div>
          <SectionTitle>{t("notes.next.topTasks")}</SectionTitle>
          <ul className="flex flex-col gap-2">
            {view.topTasks.map(({ project, task }) => (
              <li key={task.id}>
                <Link href={`/notes/project/${project.id}`} className={rowClass}>
                  <span className="flex-1">{task.data.title}</span>
                  <span className="text-xs text-muted-foreground">{project.data.name}</span>
                </Link>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      {view.stale.length > 0 ? (
        <div>
          <SectionTitle>{t("notes.next.stale")}</SectionTitle>
          <ul className="flex flex-col gap-2">
            {view.stale.map((p) => (
              <li key={p.id}>
                <Link href={`/notes/project/${p.id}`} className={rowClass}>
                  {p.data.name}
                </Link>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      {view.toTry.length > 0 ? (
        <div>
          <SectionTitle>{t("notes.next.toTry")}</SectionTitle>
          <ul className="flex flex-col gap-2">
            {view.toTry.map((item) => (
              <li key={item.id} className={rowClass}>
                {item.data.text}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </section>
  );
}
