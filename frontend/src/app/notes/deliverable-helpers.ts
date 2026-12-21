import {
  DELIVERABLE_STATUSES,
  type DeliverableFeedback,
  type DeliverableStatus,
  type NotesItem,
  type NotesItemOf,
} from "@backend/shared/notes";

type Deliverable = NotesItemOf<"deliverable">;

export function projectDeliverables(items: Iterable<NotesItem>, projectId: string): Deliverable[] {
  const found: Deliverable[] = [];
  for (const item of items) {
    if (item.type === "deliverable" && item.deletedAt === null && item.archivedAt === null && item.data.projectId === projectId) found.push(item);
  }
  return found;
}

export function byDeadline(a: Deliverable, b: Deliverable): number {
  if (a.data.deadline && b.data.deadline) return a.data.deadline.localeCompare(b.data.deadline);
  if (a.data.deadline) return -1;
  if (b.data.deadline) return 1;
  return a.createdAt - b.createdAt;
}

export function groupByStatus(deliverables: readonly Deliverable[]): { status: DeliverableStatus; items: Deliverable[] }[] {
  return DELIVERABLE_STATUSES.map((status) => ({
    status,
    items: deliverables.filter((d) => d.data.status === status).sort(byDeadline),
  })).filter((group) => group.items.length > 0);
}

export interface LinkedCounts {
  entries: number;
  pages: number;
  questions: number;
  meetings: number;
}

export function linkedCounts(items: Iterable<NotesItem>, deliverableId: string): LinkedCounts {
  const counts: LinkedCounts = { entries: 0, pages: 0, questions: 0, meetings: 0 };
  for (const item of items) {
    if (item.deletedAt !== null) continue;
    if (item.type === "entry" && item.data.deliverableId === deliverableId) counts.entries += 1;
    else if (item.type === "page" && item.data.deliverableId === deliverableId) counts.pages += 1;
    else if (item.type === "question" && item.data.deliverableId === deliverableId) counts.questions += 1;
    else if (item.type === "meeting" && item.data.deliverableId === deliverableId) counts.meetings += 1;
  }
  return counts;
}

export const totalLinked = (c: LinkedCounts) => c.entries + c.pages + c.questions + c.meetings;

export function addFeedback(list: readonly DeliverableFeedback[], date: string, from: string): DeliverableFeedback[] {
  const name = from.trim();
  if (!date || !name) return [...list];
  return [...list, { date, from: name, entryId: null }].sort((a, b) => b.date.localeCompare(a.date));
}

export function removeFeedback(list: readonly DeliverableFeedback[], index: number): DeliverableFeedback[] {
  return list.filter((_, i) => i !== index);
}

export function normalizeDocUrl(value: string): string | null {
  const url = value.trim();
  if (!url) return null;
  return /^https?:\/\//i.test(url) ? url : `https://${url}`;
}
