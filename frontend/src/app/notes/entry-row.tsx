"use client";

import { AlertTriangle, CheckCircle2, MoreHorizontal, Pin, Users } from "lucide-react";
import Link from "next/link";
import { memo, type RefObject, useEffect, useRef, useState } from "react";
import { firstLine, type NotesItem, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { LightMarkdown } from "../todo/light-markdown";
import { copyEntry } from "./copy-for-ai";
import { DeliverableSheet } from "./deliverable-sheet";
import { EntryAttachments, PendingUploads } from "./entry-attachments";
import { entryToQuestion, entryToToTry } from "./entry-conversions";
import { entryToTask } from "./capture-actions";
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

type Sheet = "topics" | "deliverable" | null;

export function EntryActions({ entry, onToast, onConflict, open: controlled, onOpenChange }: EntryActionsProps) {
  const [own, setOwn] = useState(false);
  const [sheet, setSheet] = useState<Sheet>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const hadSheet = useRef(false);
  const open = controlled ?? own;
  useEffect(() => {
    if (hadSheet.current && !sheet) trigger.current?.focus();
    hadSheet.current = sheet !== null;
  }, [sheet]);
  const setOpen = (value: boolean) => {
    setOwn(value);
    onOpenChange?.(value);
  };
  return (
    <div className="relative">
      <button
        ref={trigger}
        type="button"
        aria-label={t("notes.entry.menu")}
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        className="grid size-11 place-items-center rounded-lg text-muted-foreground hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
      >
        <MoreHorizontal className="size-4" />
      </button>
      {open || sheet ? (
        <EntryMenu
          entry={entry}
          open={open}
          sheet={sheet}
          onSheet={setSheet}
          onClose={() => setOpen(false)}
          onToast={onToast}
          onConflict={onConflict}
          trigger={trigger}
        />
      ) : null}
    </div>
  );
}

interface EntryMenuProps {
  entry: Entry;
  open: boolean;
  sheet: Sheet;
  onSheet: (sheet: Sheet) => void;
  onClose: () => void;
  onToast: (t: ToastState) => void;
  onConflict: (id: string) => void;
  trigger: RefObject<HTMLButtonElement | null>;
}

function EntryMenu({ entry, open, sheet, onSheet, onClose, onToast, onConflict, trigger }: EntryMenuProps) {
  const store = useStore();
  const list = useRef<HTMLUListElement>(null);
  useEffect(() => {
    if (open) list.current?.querySelector<HTMLButtonElement>("[role=menuitem]")?.focus();
  }, [open]);
  const homeProject = entry.data.home?.type === "project" ? entry.data.home.id : null;
  const act = (fn: () => void) => () => {
    fn();
    onClose();
  };
  const actions = [
    {
      label: entry.data.pinned ? t("notes.entry.unpin") : t("notes.entry.pin"),
      run: () => store.update(entry, { data: { pinned: !entry.data.pinned } }),
    },
    { label: t("notes.entry.topics"), run: () => onSheet("topics") },
    ...(homeProject ? [{ label: t("notes.entry.deliverable"), run: () => onSheet("deliverable") }] : []),
    {
      label: t("notes.entry.makeTask"),
      run: () => {
        const made = entryToTask(store, entry);
        onToast({ message: t("notes.entry.taskMade"), undo: () => store.remove(made) });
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
    ...(entry.conflict
      ? [
          {
            label: t("notes.entry.conflict"),
            run: () => {
              trigger.current?.focus();
              onConflict(entry.id);
            },
          },
        ]
      : []),
  ];
  return (
    <>
      {open ? (
        <ul ref={list} role="menu" onKeyDown={(e) => e.key === "Escape" && onClose()} className="absolute top-11 right-0 z-30 min-w-44 rounded-xl border border-border bg-card py-1">
          {actions.map((a) => (
            <li key={a.label}>
              <button type="button" role="menuitem" onClick={act(a.run)} className="min-h-11 w-full px-4 text-left text-sm hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
                {a.label}
              </button>
            </li>
          ))}
        </ul>
      ) : null}
      {sheet === "topics" ? <TopicPicker entry={entry} onClose={() => onSheet(null)} /> : null}
      {sheet === "deliverable" && homeProject ? (
        <DeliverableSheet
          projectId={homeProject}
          value={entry.data.deliverableId}
          onChange={(deliverableId) => store.update(entry, { data: { deliverableId } })}
          onClose={() => onSheet(null)}
        />
      ) : null}
    </>
  );
}

export function EntryBody({ entry, folded = false }: { entry: Entry; folded?: boolean }) {
  if (folded) return <p className="truncate text-sm text-muted-foreground">{firstLine(entry.data.text)}</p>;
  return (
    <div className="min-w-0 space-y-2">
      {entry.data.text ? <LightMarkdown source={entry.data.text} /> : null}
      {entry.data.attachments.length > 0 ? <EntryAttachments attachments={entry.data.attachments} /> : null}
      <PendingUploads entryId={entry.id} />
    </div>
  );
}

type Topic = NotesItemOf<"topic">;

interface RowCardProps {
  item: TimelineItem;
  home: NotesItem | undefined;
  topics: readonly Topic[];
  onToast: (t: ToastState) => void;
  onConflict: (id: string) => void;
}

export function rowTopics(item: TimelineItem, get: (id: string) => NotesItem | undefined): Topic[] {
  return item.type === "entry" ? visibleTopics(item.data.topics ?? [], get) : [];
}

export function rowHome(item: TimelineItem, get: (id: string) => NotesItem | undefined): NotesItem | undefined {
  return item.type === "entry" && item.data.home ? get(item.data.home.id) : undefined;
}

const sameTopics = (a: readonly Topic[], b: readonly Topic[]) => a.length === b.length && a.every((topic, i) => topic === b[i]);

export const TimelineRowCard = memo(function TimelineRowCard({ item, home, topics, onToast, onConflict }: RowCardProps) {
  const [menu, setMenu] = useState(false);
  const longPress = useLongPress(() => setMenu(true));
  if (item.type !== "entry") {
    const Icon = item.type === "task" ? CheckCircle2 : Users;
    const at = item.type === "task" ? (item.data.doneAt ?? item.createdAt) : item.createdAt;
    return (
      <div className="flex items-center gap-2 px-1 py-1 text-sm text-muted-foreground">
        <Icon className="size-4 shrink-0" aria-hidden="true" />
        <span className="text-xs">{item.type === "task" ? t("notes.timeline.taskDone") : t("notes.timeline.meeting")}</span>
        <span className="truncate text-foreground">{item.data.title}</span>
        <span className="ml-auto text-xs tabular-nums">{time(at)}</span>
      </div>
    );
  }
  return (
    <article className="rounded-xl bg-card p-3 [-webkit-touch-callout:none]" {...longPress}>
      <div className="flex items-start gap-2">
        <div className="min-w-0 flex-1">
          <EntryBody entry={item} />
          <div className="mt-2 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
            <span className="tabular-nums">{time(item.createdAt)}</span>
            {home && home.type === "project" ? (
              <Link href={`/notes/project/${home.id}`} className="inline-flex min-h-11 items-center gap-1.5 rounded-lg bg-foreground/[0.06] px-2 focus-visible:outline-2 focus-visible:outline-brand">
                <ContextDot context={home.context} />
                {home.data.name}
              </Link>
            ) : null}
            {topics.map((topic) => (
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
              <button type="button" onClick={() => onConflict(item.id)} className="inline-flex min-h-11 items-center gap-1 rounded-lg px-2 text-[#ff4757] ring-1 ring-[#ff4757]/40 focus-visible:outline-2 focus-visible:outline-brand">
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
}, (prev, next) =>
  prev.item === next.item &&
  prev.home === next.home &&
  prev.onToast === next.onToast &&
  prev.onConflict === next.onConflict &&
  sameTopics(prev.topics, next.topics));

export function TimelineRowView({ item, onToast, onConflict }: { item: TimelineItem; onToast: (t: ToastState) => void; onConflict: (id: string) => void }) {
  const store = useStore();
  return (
    <TimelineRowCard
      item={item}
      home={rowHome(item, store.get)}
      topics={rowTopics(item, store.get)}
      onToast={onToast}
      onConflict={onConflict}
    />
  );
}
