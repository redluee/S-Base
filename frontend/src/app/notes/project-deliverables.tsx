"use client";

import { ExternalLink } from "lucide-react";
import { useMemo, useState } from "react";
import { DELIVERABLE_STATUSES, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { addFeedback, groupByStatus, linkedCounts, normalizeDocUrl, projectDeliverables, removeFeedback, totalLinked } from "./deliverable-helpers";
import { useStore } from "./store-context";
import { Chip, EmptyState, SectionTitle } from "./ui";

type Deliverable = NotesItemOf<"deliverable">;
type Project = NotesItemOf<"project">;

const field = "min-h-11 w-full rounded-lg border border-border bg-background px-3 text-sm";

export function ProjectDeliverables({ project }: { project: Project }) {
  const store = useStore();
  const [name, setName] = useState("");
  const [adding, setAdding] = useState(false);
  const deliverables = useMemo(() => projectDeliverables(store.items.values(), project.id), [store.items, project.id]);
  const groups = useMemo(() => groupByStatus(deliverables), [deliverables]);

  const create = () => {
    if (!name.trim()) return;
    store.create({
      type: "deliverable",
      context: project.context,
      subcategory: project.subcategory,
      private: project.private,
      data: { name: name.trim(), projectId: project.id, status: "notStarted", deadline: null, docUrl: null, feedback: [], sourceIds: [] },
    });
    setName("");
    setAdding(false);
  };

  return (
    <section className="flex flex-col gap-2">
      <div className="flex items-center gap-2">
        <div className="flex-1"><SectionTitle>{t("notes.deliverables.title")}</SectionTitle></div>
        {!adding ? (
          <button type="button" onClick={() => setAdding(true)} className="min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
            {t("notes.deliverables.add")}
          </button>
        ) : null}
      </div>
      {adding ? (
        <form
          className="flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            create();
          }}
        >
          <input autoFocus value={name} onChange={(e) => setName(e.target.value)} placeholder={t("notes.deliverables.name")} aria-label={t("notes.deliverables.name")} className={`${field} flex-1`} />
          <button type="submit" className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
            {t("notes.deliverables.create")}
          </button>
        </form>
      ) : null}
      {groups.length === 0 && !adding ? <EmptyState>{t("notes.deliverables.empty")}</EmptyState> : null}
      {groups.map((group) => (
        <div key={group.status} className="flex flex-col gap-1">
          <SectionTitle>
            {t(`notes.deliverables.status.${group.status}`)} <span className="tabular-nums">({group.items.length})</span>
          </SectionTitle>
          {group.items.map((d) => (
            <DeliverableCard key={d.id} deliverable={d} />
          ))}
        </div>
      ))}
    </section>
  );
}

function DeliverableCard({ deliverable }: { deliverable: Deliverable }) {
  const store = useStore();
  const [open, setOpen] = useState(false);
  const [from, setFrom] = useState("");
  const [date, setDate] = useState(() => new Date().toISOString().slice(0, 10));
  const counts = useMemo(() => linkedCounts(store.items.values(), deliverable.id), [store.items, deliverable.id]);
  const { data } = deliverable;
  const patch = (next: Partial<typeof data>) => store.update(deliverable, { data: next });

  return (
    <article className="rounded-xl bg-card text-sm">
      <button type="button" aria-expanded={open} onClick={() => setOpen(!open)} className="flex min-h-11 w-full flex-wrap items-center gap-x-3 gap-y-1 px-3 py-2 text-left focus-visible:outline-2 focus-visible:outline-brand">
        <span className="min-w-0 flex-1 truncate font-medium">{data.name || t("notes.deliverables.untitled")}</span>
        {data.deadline ? <span className="text-xs text-muted-foreground tabular-nums">{new Date(data.deadline).toLocaleDateString("nl-NL")}</span> : null}
        <span className="text-xs text-muted-foreground tabular-nums" title={t("notes.deliverables.linkedDetail", { entries: String(counts.entries), pages: String(counts.pages), questions: String(counts.questions), meetings: String(counts.meetings) })}>
          {t("notes.deliverables.linked", { count: String(totalLinked(counts)) })}
        </span>
      </button>
      {open ? (
        <div className="grid gap-3 px-3 pb-3 md:grid-cols-2">
          <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
            {t("notes.deliverables.name")}
            <input value={data.name} onChange={(e) => patch({ name: e.target.value })} className={field} />
          </label>
          <div className="flex flex-wrap gap-2 md:col-span-2" role="group" aria-label={t("notes.deliverables.status")}>
            {DELIVERABLE_STATUSES.map((status) => (
              <Chip key={status} active={data.status === status} onClick={() => patch({ status })}>
                {t(`notes.deliverables.status.${status}`)}
              </Chip>
            ))}
          </div>
          <label className="flex flex-col gap-1 text-xs text-muted-foreground">
            {t("notes.deliverables.deadline")}
            <input type="date" value={data.deadline ?? ""} onChange={(e) => patch({ deadline: e.target.value || null })} className={field} />
          </label>
          <label className="flex flex-col gap-1 text-xs text-muted-foreground">
            {t("notes.deliverables.docUrl")}
            <span className="flex gap-2">
              <input
                key={data.docUrl ?? ""}
                type="url"
                defaultValue={data.docUrl ?? ""}
                onBlur={(e) => patch({ docUrl: normalizeDocUrl(e.target.value) })}
                className={field}
              />
              {data.docUrl ? (
                <a href={data.docUrl} target="_blank" rel="noreferrer" aria-label={t("notes.deliverables.openDoc")} className="grid size-11 shrink-0 place-items-center rounded-lg bg-foreground/[0.08] focus-visible:outline-2 focus-visible:outline-brand">
                  <ExternalLink className="size-4" aria-hidden="true" />
                </a>
              ) : null}
            </span>
          </label>
          <div className="flex flex-col gap-2 md:col-span-2">
            <SectionTitle>{t("notes.deliverables.feedback")}</SectionTitle>
            {data.feedback.length === 0 ? <p className="text-xs text-muted-foreground">{t("notes.deliverables.feedbackNone")}</p> : null}
            {data.feedback.map((f, i) => (
              <p key={`${f.date}-${f.from}-${i}`} className="flex items-center gap-2">
                <span className="tabular-nums text-muted-foreground">{new Date(f.date).toLocaleDateString("nl-NL")}</span>
                <span className="flex-1">{f.from}</span>
                <button type="button" onClick={() => patch({ feedback: removeFeedback(data.feedback, i) })} aria-label={t("notes.deliverables.feedbackRemove")} className="min-h-11 px-3 text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
                  ×
                </button>
              </p>
            ))}
            <form
              className="flex flex-wrap gap-2"
              onSubmit={(e) => {
                e.preventDefault();
                if (!from.trim()) return;
                patch({ feedback: addFeedback(data.feedback, date, from) });
                setFrom("");
              }}
            >
              <input type="date" value={date} onChange={(e) => setDate(e.target.value)} aria-label={t("notes.deliverables.feedbackDate")} className={`${field} w-auto`} />
              <input value={from} onChange={(e) => setFrom(e.target.value)} placeholder={t("notes.deliverables.feedbackFrom")} aria-label={t("notes.deliverables.feedbackFrom")} className={`${field} min-w-0 flex-1`} />
              <button type="submit" className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
                {t("notes.deliverables.feedbackAdd")}
              </button>
            </form>
          </div>
        </div>
      ) : null}
    </article>
  );
}
