import type { ListRun, RunSnapshotGroup } from "@backend/types/lists";
import type { Progress } from "@backend/shared/lists";

export function snapshotScore(snapshot: RunSnapshotGroup[] | null): Progress {
  const items = (snapshot ?? []).flatMap((group) => group.items);
  return { done: items.filter((item) => item.checked).length, total: items.length };
}

export function formatRunDate(iso: string | null): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("nl-NL", {
    timeZone: "Europe/Amsterdam",
    weekday: "short",
    day: "numeric",
    month: "short",
    year: "numeric",
  }).format(date);
}

export interface TextLabels {
  untitled: string;
  score: (done: number, total: number) => string;
  notes: string;
}

export function runAsText(run: Pick<ListRun, "title" | "note" | "finishedAt" | "snapshot">, labels: TextLabels): string {
  const score = snapshotScore(run.snapshot);
  const lines = [`${run.title?.trim() || labels.untitled} (${formatRunDate(run.finishedAt)})`, labels.score(score.done, score.total)];
  for (const group of run.snapshot ?? []) {
    lines.push("");
    if (group.name) lines.push(group.name);
    for (const item of group.items) lines.push(`${item.checked ? "[x]" : "[ ]"} ${item.title}`);
  }
  if (run.note.trim()) lines.push("", labels.notes, run.note.trim());
  return lines.join("\n");
}
