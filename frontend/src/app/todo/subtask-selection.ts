export interface CopyableSubtask {
  id: number;
  title: string;
}

export function subtasksToText(subtasks: CopyableSubtask[]): string {
  return subtasks
    .map((subtask) => subtask.title.trim())
    .filter(Boolean)
    .join("\n");
}

export function toggleSelected(selected: ReadonlySet<number>, id: number): Set<number> {
  const next = new Set(selected);
  if (!next.delete(id)) next.add(id);
  return next;
}

export function selectRange(
  ids: number[],
  selected: ReadonlySet<number>,
  anchorId: number | null,
  id: number,
): Set<number> {
  const anchor = anchorId === null ? -1 : ids.indexOf(anchorId);
  const target = ids.indexOf(id);
  if (anchor < 0 || target < 0) return toggleSelected(selected, id);
  return new Set([...selected, ...ids.slice(Math.min(anchor, target), Math.max(anchor, target) + 1)]);
}
