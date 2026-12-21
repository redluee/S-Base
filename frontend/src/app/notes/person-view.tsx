"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import { NOTES_CONTEXTS, type NotesContext, type NotesItemOf, type PersonData } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { ConflictSheet } from "./conflict-sheet";
import { TimelineRowView } from "./entry-row";
import { entriesForPerson, meetingsForPerson } from "./spaces-helpers";
import { field } from "./spaces-projects";
import { useStore } from "./store-context";
import { Chip, ContextDot, SectionTitle, Toast, type ToastState } from "./ui";

type Person = NotesItemOf<"person">;

function TextField({ label, value, onCommit, multiline }: { label: string; value: string; onCommit: (v: string) => void; multiline?: boolean }) {
  const [draft, setDraft] = useState(value);
  const [seen, setSeen] = useState(value);
  if (seen !== value) {
    setSeen(value);
    setDraft(value);
  }
  const common = {
    id: label,
    value: draft,
    onChange: (e: { target: { value: string } }) => setDraft(e.target.value),
    onBlur: () => draft !== value && onCommit(draft),
  };
  return (
    <label className="flex flex-col gap-1 text-xs text-muted-foreground">
      {label}
      {multiline ? <textarea rows={3} className={`${field} py-2 text-foreground`} {...common} /> : <input className={`${field} text-foreground`} {...common} />}
    </label>
  );
}

function PersonForm({ person }: { person: Person }) {
  const store = useStore();
  const d = person.data;
  const save = (patch: Partial<PersonData>) => store.update(person, { data: patch });
  const toggle = (c: NotesContext) => {
    const contexts = d.contexts.includes(c) ? d.contexts.filter((x) => x !== c) : [...d.contexts, c];
    store.update(person, { data: { contexts }, context: contexts[0] ?? null });
  };
  return (
    <section className="flex flex-col gap-3 rounded-xl bg-card p-4">
      <TextField label={t("notes.spaces.name")} value={d.name} onCommit={(name) => name.trim() && save({ name: name.trim() })} />
      <TextField label={t("notes.person.howKnown")} value={d.howKnown} onCommit={(howKnown) => save({ howKnown })} />
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="flex flex-col gap-1 text-xs text-muted-foreground">
          {t("notes.person.birthday")}
          <input type="date" className={`${field} text-foreground`} value={d.birthday ?? ""} onChange={(e) => save({ birthday: e.target.value || null })} />
        </label>
        <TextField label={t("notes.person.contact")} value={d.contact} onCommit={(contact) => save({ contact })} />
      </div>
      <TextField label={t("notes.person.notes")} value={d.notes} onCommit={(notes) => save({ notes })} multiline />
      <div role="group" aria-label={t("notes.person.contexts")} className="flex flex-wrap gap-2">
        {NOTES_CONTEXTS.map((c) => (
          <Chip key={c} active={d.contexts.includes(c)} onClick={() => toggle(c)}>
            <ContextDot context={c} />
            {t(`notes.context.${c}`)}
          </Chip>
        ))}
      </div>
      {d.contexts.includes("zzp") ? (
        <>
          <TextField label={t("notes.person.needs")} value={d.needs ?? ""} onCommit={(needs) => save({ needs })} multiline />
          <TextField label={t("notes.person.plan")} value={d.plan ?? ""} onCommit={(plan) => save({ plan })} multiline />
        </>
      ) : null}
    </section>
  );
}

export function PersonView({ id }: { id: string }) {
  const store = useStore();
  const router = useRouter();
  const [toast, setToast] = useState<ToastState | null>(null);
  const [conflict, setConflict] = useState<string | null>(null);
  const found = store.get(id);
  const entries = useMemo(() => entriesForPerson(store.items.values(), id), [store.items, id]);
  const meetings = useMemo(() => meetingsForPerson(store.items.values(), id), [store.items, id]);
  if (!store.ready) return null;
  if (!found || found.type !== "person" || found.deletedAt !== null)
    return <p className="p-6 text-sm text-muted-foreground">{t("notes.person.notFound")}</p>;
  const person = found;
  const fmt = (at: number) => new Date(at).toLocaleDateString("nl-NL");

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link href="/notes?screen=spaces" aria-label={t("notes.person.back")} className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="min-w-0 flex-1 truncate font-display text-xl">{person.data.name}</h1>
      </header>
      <PersonForm person={person} />
      <section>
        <SectionTitle>{t("notes.person.meetings")}</SectionTitle>
        {meetings.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.person.noMeetings")}</p> : null}
        <ul className="flex flex-col gap-1">
          {meetings.map((m) => (
            <li key={m.id}>
              <Link href={`/notes/meeting/${m.id}`} className="flex min-h-11 items-center justify-between gap-2 rounded-xl bg-card px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
                <span className="truncate">{m.data.title || t("notes.meetings.untitled")}</span>
                <span className="shrink-0 text-xs text-muted-foreground">{m.data.startsAt ? fmt(Date.parse(m.data.startsAt)) : ""}</span>
              </Link>
            </li>
          ))}
        </ul>
      </section>
      <section>
        <SectionTitle>{t("notes.person.entries")}</SectionTitle>
        {entries.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.person.noEntries")}</p> : null}
        <div className="flex flex-col gap-2">
          {entries.map((e) => (
            <TimelineRowView key={e.id} item={e} onToast={setToast} onConflict={setConflict} />
          ))}
        </div>
      </section>
      <button
        type="button"
        className="min-h-11 self-start rounded-lg px-3 text-sm text-[#ff4757] hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
        onClick={() => {
          store.remove(person);
          router.push("/notes?screen=spaces");
        }}
      >
        {t("notes.person.delete")}
      </button>
      <Toast toast={toast} onClose={() => setToast(null)} />
      {conflict ? <ConflictSheet id={conflict} onClose={() => setConflict(null)} /> : null}
    </div>
  );
}
