"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo } from "react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { projectMeetings } from "./meeting-helpers";
import { useStore } from "./store-context";
import { EmptyState, SectionTitle } from "./ui";

export function ProjectMeetings({ project }: { project: NotesItemOf<"project"> }) {
  const store = useStore();
  const router = useRouter();
  const meetings = useMemo(() => projectMeetings(store.items.values(), project.id), [store.items, project.id]);

  const create = () => {
    const meeting = store.create({
      type: "meeting",
      context: project.context,
      subcategory: project.subcategory,
      private: project.private,
      data: { title: "", startsAt: null, kind: "normal", projectId: project.id, personIds: [], preparation: "", summary: "", followUps: "" },
    });
    router.push(`/notes/meeting/${meeting.id}`);
  };

  return (
    <section>
      <div className="mb-2 flex items-center gap-2">
        <div className="flex-1"><SectionTitle>{t("notes.meetings.title")}</SectionTitle></div>
        <button type="button" onClick={create} className="min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.meetings.new")}
        </button>
      </div>
      {meetings.length === 0 ? <EmptyState>{t("notes.meetings.none")}</EmptyState> : null}
      <ul className="flex flex-col gap-1">
        {meetings.map((m) => (
          <li key={m.id}>
            <Link href={`/notes/meeting/${m.id}`} className="flex min-h-11 items-center gap-2 rounded-xl bg-card px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand">
              <span className="min-w-0 flex-1 truncate">{m.data.title || t("notes.meetings.untitled")}</span>
              {m.data.kind === "standup" ? <span className="text-xs text-brand">{t("notes.meetings.standupBadge")}</span> : null}
              <span className="text-xs text-muted-foreground">{m.data.startsAt ? new Date(m.data.startsAt).toLocaleString("nl-NL") : ""}</span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
