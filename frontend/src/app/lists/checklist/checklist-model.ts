import { checkDay, isDueOn, runProgress, weekdayOf, WEEKDAY_SCHEDULES, type Progress } from "@backend/shared/lists";
import { today } from "@backend/shared/dates";
import type { ListCheck, ListGroup, ListItem } from "@backend/types/lists";

export interface RowModel {
  item: ListItem;
  checked: boolean;
}

export interface SectionModel {
  id: string;
  group: ListGroup | null;
  rows: RowModel[];
  due: boolean;
  done: number;
  total: number;
  complete: boolean;
}

export interface ChecklistModel {
  due: SectionModel[];
  later: SectionModel[];
  progress: Progress;
}

interface Input {
  groups: ListGroup[];
  items: ListItem[];
  checks: ListCheck[];
  now: Date;
  showEmpty?: boolean;
}

export const UNGROUPED_ID = "ungrouped";

const byPosition = (a: { position: number }, b: { position: number }) => a.position - b.position;

function section(group: ListGroup | null, items: ListItem[], checked: Set<string>, now: Date): SectionModel {
  const schedule = group?.schedule ?? "always";
  const day = checkDay(schedule, now);
  const rows = [...items].sort(byPosition).map((item) => ({ item, checked: checked.has(`${item.id}|${day}`) }));
  const done = rows.filter((row) => row.checked).length;
  return {
    id: group?.id ?? UNGROUPED_ID,
    group,
    rows,
    due: isDueOn(schedule, today(now)),
    done,
    total: rows.length,
    complete: rows.length > 0 && done === rows.length,
  };
}

export function laterRank(schedule: ListGroup["schedule"], now: Date): number {
  const index = WEEKDAY_SCHEDULES.indexOf(weekdayOf(today(now)));
  const target = WEEKDAY_SCHEDULES.indexOf(schedule as (typeof WEEKDAY_SCHEDULES)[number]);
  return target < 0 ? 0 : (target - index + 7) % 7;
}

export function buildChecklist({ groups, items, checks, now, showEmpty = false }: Input): ChecklistModel {
  const checked = new Set(checks.map((check) => `${check.itemId}|${check.day}`));
  const sortedGroups = [...groups].sort(byPosition);
  const known = new Set(groups.map((group) => group.id));
  const loose = items.filter((item) => !item.groupId || !known.has(item.groupId));
  const all = [
    section(null, loose, checked, now),
    ...sortedGroups.map((group) => section(group, items.filter((item) => item.groupId === group.id), checked, now)),
  ].filter((entry) => showEmpty || entry.total > 0);
  const later = all
    .filter((entry) => !entry.due)
    .sort((a, b) => laterRank(a.group?.schedule ?? "always", now) - laterRank(b.group?.schedule ?? "always", now));
  return {
    due: all.filter((entry) => entry.due),
    later,
    progress: runProgress(items, groups, checks, now),
  };
}

export interface CompletionState {
  sections: Record<string, boolean>;
  all: boolean;
}

export function completionState(model: ChecklistModel): CompletionState {
  return {
    sections: Object.fromEntries(model.due.map((entry) => [entry.id, entry.complete])),
    all: model.progress.total > 0 && model.progress.done === model.progress.total,
  };
}

export interface CompletionEvents {
  sections: string[];
  all: boolean;
}

export function completionEvents(prev: CompletionState | null, next: CompletionState): CompletionEvents {
  if (!prev) return { sections: [], all: false };
  const sections = Object.entries(next.sections)
    .filter(([id, complete]) => complete && prev.sections[id] === false)
    .map(([id]) => id);
  return { sections, all: next.all && !prev.all };
}
