"use client";

import { AlertTriangle, CheckCircle2, Link2, MoreHorizontal, Pin, Users } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { firstLine, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { LightMarkdown } from "../todo/light-markdown";
import { copyEntry } from "./copy-for-ai";
import { DeliverableSheet } from "./deliverable-sheet";
import { entryToQuestion, entryToToTry } from "./entry-conversions";
import { appendPosition, projectTasks } from "./project-helpers";
import { useLongPress } from "./long-press";
import { useStore } from "./store-context";
import type { TimelineItem } from "./timeline-helpers";
import { TopicPicker } from "./topic-picker";
import { visibleTopics } from "./topic-helpers";
import { ContextDot, copyForAi, type ToastState } from "./ui";

type Entry = NotesItemOf<"entry">;

const time = (at: number) => new Date(at).toLocaleTimeString("nl-NL", { hour: "2-digit", minute: "2-digit" });

interface EntryActionsProps {
  entry: Entry;
  onToast: (t: ToastState) => void;
  onConflict: (id: string) => void;
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
}

export function EntryActions({ entry, onToast, onConflict, open: controlled, onOpenChange }: EntryActionsProps) {
  const store = useStore();
  const [own, setOwn] = useState(false);
  const [picking, setPicking] = useState(false);
  const [linking, setLinking] = useState(false);
  const open = controlled ?? own;
  const setOpen = (next: boolean | ((v: boolean) => boolean)) => {
    const value = typeof next === "function" ? next(open) : next;
    setOwn(value);
    onOpenChange?.(value);
  };
  const list = useRef<HTMLUListElement>(null);
  useEffect(() => {
    if (open) list.current?.querySelector<HTMLButtonElement>("[role=menuitem]")?.focus();
  }, [open]);
  const homeProject = entry.data.home?.type === "project" ? entry.data.home.id : null;
  const act = (fn: () => void) => () => {
    fn();
    setOpen(false);
  };
  const actions = [
    {
      label: entry.data.pinned ? t("notes.entry.unpin") : t("notes.entry.pin"),
      run: () => store.update(entry, { data: { pinned: !entry.data.pinned } }),
    },
    { label: t("notes.entry.topics"), run: () => setPicking(true) },
    ...(homeProject ? [{ label: t("notes.entry.deliverable"), run: () => setLinking(true) }] : []),
    {
      label: t("notes.entry.makeTask"),
      run: () => {
        const tasks = homeProject ? projectTasks(store.items.values(), homeProject) : [];
        store.create({
          type: "task",
          context: entry.context,
          subcategory: entry.subcategory,
          private: entry.private,
          data: {
            title: firstLine(entry.data.text).replaceAll("**", ""),
            notes: "",
            projectId: homeProject,
            position: appendPosition(tasks),
            dueDate: null,
            doneAt: null,
            sourceEntryId: entry.id,
            sourceMeetingId: null,
          },
        });
        onToast({ message: t("notes.entry.taskMade") });
      },
    },
    {
      label: t("notes.entry.question"),
      run: () => {
        const made = entryToQuestion(store, entry);
        onToast({ message: t("notes.entry.questionMade"), undo: () => store.remove(made) });
      },
    },
    {
      label: t("notes.entry.toTry"),
      run: () => {
        const made = entryToToTry(store, entry);
        onToast({ message: t("notes.entry.toTryMade"), undo: () => store.remove(made) });
      },
    },
    {
      label: t("notes.entry.copyAi"),
      run: () => void copyForAi(copyEntry(entry, entry.data.home ? store.get(entry.data.home.id) : undefined), onToast),
    },
    {
      label: t("notes.entry.archive"),
      run: () => {
        store.archive(entry);
        onToast({ message: t("notes.entry.archived"), undo: () => store.unarchive(entry) });
      },
    },
    {
      label: t("notes.entry.delete"),
      run: () => {
        store.remove(entry);
        onToast({ message: t("notes.entry.deleted"), undo: () => store.restore(entry) });
      },
    },
    ...(entry.conflict ? [{ label: t("notes.entry.conflict"), run: () => onConflict(entry.id) }] : []),
  ];
  return (
    <div className="relative">
      <button
        type="button"
        aria-label={t("notes.entry.menu")}
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
        className="grid size-11 place-items-center rounded-lg text-muted-foreground hover:bg-foreground/[0.06]"
      >
        <MoreHorizontal className="size-4" />
      </button>
      {open ? (
        <ul ref={list} role="menu" onKeyDown={(e) => e.key === "Escape" && setOpen(false)} className="absolute top-11 right-0 z-30 min-w-44 rounded-xl border border-border bg-card py-1">
          {actions.map((a) => (
            <li key={a.label}>
              <button type="button" role="menuitem" onClick={act(a.run)} className="min-h-11 w-full px-4 text-left text-sm hover:bg-foreground/[0.06]">
                {a.label}
              </button>
            </li>
          ))}
        </ul>
      ) : null}
      {picking ? <TopicPicker entry={entry} onClose={() => setPicking(false)} /> : null}
      {linking && homeProject ? (
        <DeliverableSheet
          projectId={homeProject}
          value={entry.data.deliverableId}
          onChange={(deliverableId) => store.update(entry, { data: { deliverableId } })}
          onClose={() => setLinking(false)}
        />
      ) : null}
    </div>
  );
}

export function EntryBody({ entry, folded = false }: { entry: Entry; folded?: boolean }) {
  if (folded) return <p className="truncate text-sm text-muted-foreground">{firstLine(entry.data.text)}</p>;
  const photos = entry.data.attachments.filter((a) => a.kind === "photo");
  const links = entry.data.attachments.filter((a) => a.kind === "link");
  return (
    <div className="min-w-0 space-y-2">
      {entry.data.text ? <LightMarkdown source={entry.data.text} /> : null}
      {photos.length > 0 ? (
        <div className="flex flex-wrap gap-2">
          {photos.map((p) => (
            <a key={p.url} href={p.url} target="_blank" rel="noopener noreferrer">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={p.url} alt={p.name ?? ""} loading="lazy" className="size-24 rounded-lg object-cover" />
            </a>
          ))}
        </div>
      ) : null}
      {links.length > 0 ? (
        <div className="flex flex-wrap gap-2">
          {links.map((l) => (
            <a key={l.url} href={l.url} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-8 max-w-full items-center gap-1 rounded-lg bg-foreground/[0.06] px-2 text-xs">
              <Link2 className="size-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{l.preview?.title ?? new URL(l.url).hostname}</span>
            </a>
          ))}
        </div>
      ) : null}
    </div>
  );
}

export function TimelineRowView({ item, onToast, onConflict }: { item: TimelineItem; onToast: (t: ToastState) => void; onConflict: (id: string) => void }) {
  const store = useStore();
  const [menu, setMenu] = useState(false);
  const longPress = useLongPress(() => setMenu(true));
  if (item.type !== "entry") {
    const Icon = item.type === "task" ? CheckCircle2 : Users;
    const title = item.data.title;
    const at = item.type === "task" ? (item.data.doneAt ?? item.createdAt) : item.createdAt;
    return (
      <div className="flex items-center gap-2 px-1 py-1 text-sm text-muted-foreground">
        <Icon className="size-4 shrink-0" aria-hidden="true" />
        <span className="text-xs">{item.type === "task" ? t("notes.timeline.taskDone") : t("notes.timeline.meeting")}</span>
        <span className="truncate text-foreground">{title}</span>
        <span className="ml-auto text-xs tabular-nums">{time(at)}</span>
      </div>
    );
  }
  const home = item.data.home ? store.get(item.data.home.id) : undefined;
  return (
    <article className="rounded-xl bg-card p-3 [-webkit-touch-callout:none]" {...longPress}>
      <div className="flex items-start gap-2">
        <div className="min-w-0 flex-1">
          <EntryBody entry={item} />
          <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
            <span className="tabular-nums">{time(item.createdAt)}</span>
            {home && home.type === "project" ? (
              <Link href={`/notes/project/${home.id}`} className="inline-flex min-h-8 items-center gap-1.5 rounded-lg bg-foreground/[0.06] px-2">
                <ContextDot context={home.context} />
                {home.data.name}
              </Link>
            ) : null}
            {visibleTopics(item.data.topics ?? [], store.get).map((topic) => (
              <span key={topic.id} className="rounded-lg bg-foreground/[0.06] px-2 py-0.5">
                {topic.data.name}
              </span>
            ))}
            {item.data.pinned ? (
              <span className="inline-flex items-center gap-1">
                <Pin className="size-3" aria-hidden="true" />
                {t("notes.entry.pinned")}
              </span>
            ) : null}
            {item.conflict ? (
              <button type="button" onClick={() => onConflict(item.id)} className="inline-flex min-h-8 items-center gap-1 rounded-lg px-2 text-[#ff4757] ring-1 ring-[#ff4757]/40">
                <AlertTriangle className="size-3" aria-hidden="true" />
                {t("notes.entry.conflict")}
              </button>
            ) : null}
          </div>
        </div>
        <EntryActions entry={item} onToast={onToast} onConflict={onConflict} open={menu} onOpenChange={setMenu} />
      </div>
    </article>
  );
}
