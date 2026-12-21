"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { MEETING_KINDS, type MeetingKind } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { DeliverablePicker } from "./deliverable-picker";
import { fromLocalInput, meetingEntries, toLocalInput, togglePerson, visiblePeople } from "./meeting-helpers";
import { StandupPanel } from "./standup-panel";
import { useStore } from "./store-context";
import { Chip, SectionTitle, Toast, type ToastState } from "./ui";

const field = "min-h-11 w-full rounded-lg border border-border bg-card px-3 text-sm";

export function MeetingView({ id }: { id: string }) {
  const store = useStore();
  const meeting = store.get(id);
  const [note, setNote] = useState("");
  const [personName, setPersonName] = useState("");
  const [toast, setToast] = useState<ToastState | null>(null);
  const entries = useMemo(() => meetingEntries(store.items.values(), id), [store.items, id]);

  if (!store.ready) return <p className="p-4 text-sm text-muted-foreground">{t("notes.loading")}</p>;
  if (!meeting || meeting.type !== "meeting") return <p className="p-4 text-sm">{t("notes.meeting.notFound")}</p>;

  const patch = (data: Partial<typeof meeting.data>) => store.update(meeting, { data });
  const projects = store.ofType("project").filter((p) => p.archivedAt === null && p.deletedAt === null);
  const back = meeting.data.projectId ? `/notes/project/${meeting.data.projectId}` : "/notes?screen=spaces";

  const people = visiblePeople(store.items.values());
  const addPerson = () => {
    const name = personName.trim();
    if (!name) return;
    const created = store.create({
      type: "person",
      data: { name, howKnown: "", birthday: null, contact: "", notes: "", contexts: [] },
    });
    patch({ personIds: [...meeting.data.personIds, created.id] });
    setPersonName("");
  };

  const addNote = () => {
    if (!note.trim()) return;
    store.create({
      type: "entry",
      context: meeting.context,
      subcategory: meeting.subcategory,
      private: meeting.private,
      data: { text: note.trim(), attachments: [], home: { type: "meeting", id }, topics: [], pinned: false, journal: false },
    });
    setNote("");
  };

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href={back} aria-label={t("notes.meeting.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="min-w-0 flex-1 truncate font-display text-xl">{meeting.data.title || t("notes.meetings.untitled")}</h1>
      </header>

      <section className="grid gap-3 rounded-xl bg-card p-4 md:grid-cols-2">
        <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
          {t("notes.meeting.title")}
          <input value={meeting.data.title} onChange={(e) => patch({ title: e.target.value })} className={field} />
        </label>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground">
          {t("notes.meeting.startsAt")}
          <input
            type="datetime-local"
            value={toLocalInput(meeting.data.startsAt)}
            onChange={(e) => patch({ startsAt: fromLocalInput(e.target.value) })}
            className={field}
          />
        </label>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground">
          {t("notes.meeting.project")}
          <select value={meeting.data.projectId ?? ""} onChange={(e) => patch({ projectId: e.target.value || null, deliverableId: null })} className={field}>
            <option value="">{t("notes.meeting.noProject")}</option>
            {projects.map((p) => (
              <option key={p.id} value={p.id}>
                {p.data.name}
              </option>
            ))}
          </select>
        </label>
        <DeliverablePicker
          projectId={meeting.data.projectId}
          value={meeting.data.deliverableId}
          onChange={(deliverableId) => patch({ deliverableId })}
          className={field}
        />
        <div className="flex flex-wrap items-center gap-2 md:col-span-2" role="group" aria-label={t("notes.meeting.kind")}>
          {MEETING_KINDS.map((kind: MeetingKind) => (
            <Chip key={kind} active={meeting.data.kind === kind} onClick={() => patch({ kind })}>
              {t(`notes.meeting.kind.${kind}`)}
            </Chip>
          ))}
        </div>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
          {t("notes.meeting.preparation")}
          <textarea value={meeting.data.preparation} onChange={(e) => patch({ preparation: e.target.value })} rows={3} className={`${field} py-2`} />
        </label>
        <div className="flex flex-col gap-2 md:col-span-2">
          <span className="text-xs text-muted-foreground">{t("notes.meeting.people")}</span>
          <div className="flex flex-wrap items-center gap-2" role="group" aria-label={t("notes.meeting.people")}>
            {people.length === 0 ? <span className="text-sm text-muted-foreground">{t("notes.meeting.noPeople")}</span> : null}
            {people.map((person) => (
              <Chip
                key={person.id}
                active={meeting.data.personIds.includes(person.id)}
                onClick={() => patch({ personIds: togglePerson(meeting.data.personIds, person.id) })}
              >
                {person.data.name}
              </Chip>
            ))}
          </div>
          <form
            className="flex gap-2"
            onSubmit={(e) => {
              e.preventDefault();
              addPerson();
            }}
          >
            <input value={personName} onChange={(e) => setPersonName(e.target.value)} placeholder={t("notes.meeting.newPerson")} aria-label={t("notes.meeting.newPerson")} className={`${field} flex-1`} />
            <button type="submit" className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
              {t("notes.meeting.add")}
            </button>
          </form>
        </div>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
          {t("notes.meeting.summary")}
          <textarea value={meeting.data.summary} onChange={(e) => patch({ summary: e.target.value })} rows={4} className={`${field} py-2`} />
        </label>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
          {t("notes.meeting.followUps")}
          <textarea value={meeting.data.followUps} onChange={(e) => patch({ followUps: e.target.value })} rows={3} className={`${field} py-2`} />
        </label>
      </section>

      {meeting.data.kind === "standup" ? (
        <StandupPanel
          title={meeting.data.title}
          summary={meeting.data.summary}
          projectId={meeting.data.projectId}
          handled={meeting.data.handledProposals}
          onChange={patch}
          onToast={setToast}
        />
      ) : null}

      <section className="flex flex-col gap-2">
        <SectionTitle>{t("notes.meeting.notes")}</SectionTitle>
        <form
          className="flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            addNote();
          }}
        >
          <input value={note} onChange={(e) => setNote(e.target.value)} placeholder={t("notes.meeting.quickAdd")} aria-label={t("notes.meeting.quickAdd")} className={`${field} flex-1`} />
          <button type="submit" className="min-h-11 rounded-lg bg-foreground/[0.08] px-4 text-sm focus-visible:outline-2 focus-visible:outline-brand">
            {t("notes.meeting.add")}
          </button>
        </form>
        {entries.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.meeting.noNotes")}</p> : null}
        {entries.map((entry) => (
          <article key={entry.id} className="rounded-xl bg-card p-3 text-sm">
            <p className="whitespace-pre-wrap">{entry.data.text}</p>
            <p className="mt-1 text-xs text-muted-foreground">{new Date(entry.createdAt).toLocaleString("nl-NL")}</p>
          </article>
        ))}
      </section>
      <Toast toast={toast} onClose={() => setToast(null)} />
    </div>
  );
}
