"use client";

import Link from "next/link";
import { useState } from "react";
import {
  MAX_PINNED_PROJECTS,
  NOTES_CONTEXTS,
  type NotesContext,
  type NotesItemOf,
  PROJECT_STATUSES,
  type ProjectData,
  type ProjectStatus,
} from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { useStore } from "./store-context";
import type { ContextFilter } from "./spaces-helpers";
import { isVisible } from "./timeline-helpers";
import { ContextDot, SectionTitle } from "./ui";

type Project = NotesItemOf<"project">;
export const field = "min-h-11 w-full rounded-lg border border-border bg-card px-3 text-sm";
const EMPTY: ProjectData = { name: "", goal: "", status: "active", startDate: null, endDate: null, pinnedFilter: false };

function ProjectForm({ project, onDone }: { project: Project | null; onDone: () => void }) {
  const store = useStore();
  const [data, setData] = useState<ProjectData>(project?.data ?? EMPTY);
  const [context, setContext] = useState<NotesContext | null>(project?.context ?? store.lastContext);
  const pinnedOthers = store.ofType("project").filter((p) => isVisible(p) && p.data.pinnedFilter && p.id !== project?.id).length;
  const pinBlocked = !data.pinnedFilter && pinnedOthers >= MAX_PINNED_PROJECTS;
  const set = (patch: Partial<ProjectData>) => setData((d) => ({ ...d, ...patch }));

  return (
    <form
      className="flex flex-col gap-3 rounded-xl bg-card p-3"
      onSubmit={(e) => {
        e.preventDefault();
        if (!data.name.trim()) return;
        const clean = { ...data, name: data.name.trim() };
        if (project) store.update(project, { data: clean, context });
        else store.create({ type: "project", context, data: clean });
        onDone();
      }}
    >
      <input className={field} placeholder={t("notes.spaces.name")} aria-label={t("notes.spaces.name")} value={data.name} onChange={(e) => set({ name: e.target.value })} />
      <textarea className={`${field} py-2`} placeholder={t("notes.spaces.goal")} aria-label={t("notes.spaces.goal")} value={data.goal} onChange={(e) => set({ goal: e.target.value })} />
      <div className="grid grid-cols-2 gap-2">
        <select className={field} aria-label={t("notes.capture.context")} value={context ?? ""} onChange={(e) => setContext((e.target.value || null) as NotesContext | null)}>
          <option value="">{t("notes.capture.noContext")}</option>
          {NOTES_CONTEXTS.map((c) => (
            <option key={c} value={c}>
              {t(`notes.context.${c}`)}
            </option>
          ))}
        </select>
        <select className={field} aria-label={t("notes.spaces.status")} value={data.status} onChange={(e) => set({ status: e.target.value as ProjectStatus })}>
          {PROJECT_STATUSES.map((s) => (
            <option key={s} value={s}>
              {t(`notes.status.${s}`)}
            </option>
          ))}
        </select>
        <label className="text-xs text-muted-foreground">
          {t("notes.spaces.start")}
          <input type="date" className={field} value={data.startDate ?? ""} onChange={(e) => set({ startDate: e.target.value || null })} />
        </label>
        <label className="text-xs text-muted-foreground">
          {t("notes.spaces.end")}
          <input type="date" className={field} value={data.endDate ?? ""} onChange={(e) => set({ endDate: e.target.value || null })} />
        </label>
      </div>
      <label className="flex min-h-11 items-center gap-2 text-sm">
        <input type="checkbox" className="size-5" checked={data.pinnedFilter} disabled={pinBlocked} onChange={(e) => set({ pinnedFilter: e.target.checked })} />
        {t("notes.spaces.pinnedFilter")}
      </label>
      {pinBlocked ? <p className="text-xs text-muted-foreground">{t("notes.spaces.pinnedMax", { max: String(MAX_PINNED_PROJECTS) })}</p> : null}
      <div className="flex justify-end gap-2">
        <button type="button" onClick={onDone} className="min-h-11 px-4 text-sm text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.spaces.cancel")}
        </button>
        <button type="submit" className="min-h-11 rounded-lg bg-brand px-5 text-sm font-medium text-black focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.spaces.save")}
        </button>
      </div>
    </form>
  );
}

export function SpacesProjects({ filter }: { filter: ContextFilter }) {
  const store = useStore();
  const [editing, setEditing] = useState<string | null>(null);
  const projects = store
    .ofType("project")
    .filter((p) => isVisible(p) && (filter === null || p.context === filter))
    .sort((a, b) => a.data.name.localeCompare(b.data.name));
  const groups: (NotesContext | null)[] = [...NOTES_CONTEXTS, null];

  return (
    <section className="flex flex-col gap-3">
      <div className="flex items-center justify-between">
        <SectionTitle>{t("notes.spaces.projects")}</SectionTitle>
        <button type="button" onClick={() => setEditing("new")} className="min-h-11 rounded-lg px-3 text-sm text-brand hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          {t("notes.spaces.new")}
        </button>
      </div>
      {editing === "new" ? <ProjectForm project={null} onDone={() => setEditing(null)} /> : null}
      {projects.length === 0 && editing !== "new" ? <p className="text-sm text-muted-foreground">{t("notes.spaces.empty")}</p> : null}
      {groups.map((context) => {
        const list = projects.filter((p) => p.context === context);
        if (list.length === 0) return null;
        return (
          <div key={context ?? "none"} className="flex flex-col gap-2">
            <h3 className="flex items-center gap-2 text-sm font-medium">
              <ContextDot context={context} />
              {context ? t(`notes.context.${context}`) : t("notes.spaces.noContext")}
            </h3>
            {list.map((p) =>
              editing === p.id ? (
                <ProjectForm key={p.id} project={p} onDone={() => setEditing(null)} />
              ) : (
                <div key={p.id} className="flex items-center gap-2 rounded-xl bg-card px-3 py-1">
                  <Link href={`/notes/project/${p.id}`} className="flex min-h-11 flex-1 flex-col justify-center focus-visible:outline-2 focus-visible:outline-brand">
                    <span className="text-sm">{p.data.name}</span>
                    <span className="text-xs text-muted-foreground">
                      {t(`notes.status.${p.data.status}`)}
                      {p.data.pinnedFilter ? ` · ${t("notes.entry.pinned")}` : ""}
                    </span>
                  </Link>
                  <button type="button" onClick={() => setEditing(p.id)} className="min-h-11 px-3 text-sm text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
                    {t("notes.spaces.edit")}
                  </button>
                </div>
              ),
            )}
          </div>
        );
      })}
    </section>
  );
}
