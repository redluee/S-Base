import type { NotesItem, NotesItemOf } from "@backend/shared/notes";
import { openTasks, projectTasks } from "./project-helpers";
import { isVisible } from "./timeline-helpers";

export const STANDUP_SECTIONS = ["did", "will", "stuck", "solve"] as const;
export type StandupSection = (typeof STANDUP_SECTIONS)[number];
export type StandupLines = Record<StandupSection, string[]>;

export interface StandupProposal {
  key: string;
  section: StandupSection;
  text: string;
}

const WEEK = 7 * 86_400_000;

export const emptyStandup = (): StandupLines => ({ did: [], will: [], stuck: [], solve: [] });

export function proposeStandup(items: Iterable<NotesItem>, now: number, projectId: string | null): StandupProposal[] {
  const all = [...items];
  const proposals: StandupProposal[] = [];
  const inScope = (id: string | null) => projectId === null || id === projectId;

  const finished = all
    .filter(
      (i): i is NotesItemOf<"task"> =>
        i.type === "task" && isVisible(i) && i.data.doneAt !== null && i.data.doneAt >= now - WEEK && inScope(i.data.projectId),
    )
    .sort((a, b) => (a.data.doneAt ?? 0) - (b.data.doneAt ?? 0) || a.id.localeCompare(b.id));
  for (const task of finished) proposals.push({ key: `did-${task.id}`, section: "did", text: task.data.title });

  const projects = all
    .filter((i): i is NotesItemOf<"project"> => i.type === "project" && isVisible(i) && inScope(i.id))
    .sort((a, b) => a.data.name.localeCompare(b.data.name) || a.id.localeCompare(b.id));
  for (const project of projects) {
    const top = openTasks(projectTasks(all, project.id))[0];
    if (top) proposals.push({ key: `will-${top.id}`, section: "will", text: top.data.title });
  }

  const questions = all
    .filter(
      (i): i is NotesItemOf<"question"> =>
        i.type === "question" && isVisible(i) && i.data.state === "open" && inScope(i.data.projectId),
    )
    .sort((a, b) => b.data.lastTouched - a.data.lastTouched || a.id.localeCompare(b.id));
  for (const q of questions) proposals.push({ key: `stuck-${q.id}`, section: "stuck", text: q.data.text });
  return proposals;
}

export function renderStandup(lines: StandupLines, headings: Record<StandupSection, string>): string {
  return STANDUP_SECTIONS.filter((s) => lines[s].length > 0)
    .map((s) => `## ${headings[s]}\n${lines[s].map((l) => `- ${l}`).join("\n")}`)
    .join("\n\n");
}

export function parseStandup(summary: string, headings: Record<StandupSection, string>): StandupLines {
  const lines = emptyStandup();
  let current: StandupSection | null = null;
  for (const raw of summary.split("\n")) {
    const line = raw.trim();
    if (line.startsWith("## ")) {
      current = STANDUP_SECTIONS.find((s) => headings[s] === line.slice(3).trim()) ?? null;
    } else if (current && line.startsWith("- ") && line.length > 2) lines[current].push(line.slice(2));
  }
  return lines;
}

export function standupRest(summary: string, headings: Record<StandupSection, string>): string {
  const kept: string[] = [];
  let inSection = false;
  for (const raw of summary.split("\n")) {
    const line = raw.trim();
    if (line.startsWith("## ")) inSection = STANDUP_SECTIONS.some((s) => headings[s] === line.slice(3).trim());
    if (!inSection) kept.push(raw);
  }
  return kept.join("\n").trim();
}

export function updateStandup(summary: string, lines: StandupLines, headings: Record<StandupSection, string>): string {
  return [standupRest(summary, headings), renderStandup(lines, headings)].filter((part) => part.length > 0).join("\n\n");
}

export function standupMarkdown(title: string, summary: string): string {
  return `# ${title.trim()}\n\n${summary.trim()}\n`;
}

export function markHandled(handled: readonly string[] | undefined, key: string): string[] {
  const list = handled ?? [];
  return list.includes(key) ? [...list] : [...list, key];
}

export function pendingProposals(
  proposals: readonly StandupProposal[],
  handled: readonly string[] | undefined,
  lines: StandupLines,
): StandupProposal[] {
  const done = new Set(handled ?? []);
  return proposals.filter((p) => !done.has(p.key) && !lines[p.section].includes(p.text));
}
