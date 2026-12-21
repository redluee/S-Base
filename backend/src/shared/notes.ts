export const NOTES_SCHEMA_VERSION = 1;

export const NOTES_CONTEXTS = ["college", "work", "zzp", "private"] as const;
export type NotesContext = (typeof NOTES_CONTEXTS)[number];

export const NOTES_SUBCATEGORIES: Record<NotesContext, readonly string[]> = {
  college: ["minor", "internship"],
  work: [],
  zzp: ["photography", "it"],
  private: [],
};

export const NOTES_ACCENTS = {
  blue: "#2979ff",
  teal: "#00e3a4",
  green: "#76ff03",
  yellow: "#ffeb3b",
  orange: "#ff9f1c",
  red: "#ff4757",
  purple: "#aa00ff",
} as const;
export type NotesAccent = keyof typeof NOTES_ACCENTS;

export const NOTES_CONTEXT_ACCENT: Record<NotesContext, NotesAccent> = {
  college: "blue",
  work: "orange",
  zzp: "purple",
  private: "teal",
};

export const NOTES_TYPES = [
  "entry",
  "page",
  "project",
  "task",
  "question",
  "meeting",
  "person",
  "list",
  "listItem",
  "habit",
  "checkin",
  "deliverable",
  "topic",
] as const;
export type NotesType = (typeof NOTES_TYPES)[number];

export const ATTACHMENT_KINDS = ["photo", "video", "link", "file", "recording"] as const;
export type AttachmentKind = (typeof ATTACHMENT_KINDS)[number];

export const PROJECT_STATUSES = ["active", "paused", "done"] as const;
export const QUESTION_STATES = ["open", "answered", "dropped"] as const;
export const MEETING_KINDS = ["normal", "standup"] as const;
export const LIST_KINDS = ["toTry", "groceries", "wishlist", "other"] as const;
export const HABIT_KINDS = ["yesNo", "number"] as const;
export const DELIVERABLE_STATUSES = ["notStarted", "draft", "feedback", "done"] as const;
export const HOME_TYPES = ["project", "meeting", "person", "list"] as const;

export type ProjectStatus = (typeof PROJECT_STATUSES)[number];
export type QuestionState = (typeof QUESTION_STATES)[number];
export type MeetingKind = (typeof MEETING_KINDS)[number];
export type ListKind = (typeof LIST_KINDS)[number];
export type HabitKind = (typeof HABIT_KINDS)[number];
export type DeliverableStatus = (typeof DELIVERABLE_STATUSES)[number];
export type HomeType = (typeof HOME_TYPES)[number];

export interface Attachment {
  kind: AttachmentKind;
  url: string;
  name?: string;
  hash?: string;
  size?: number;
  mime?: string;
  preview?: { title?: string; description?: string; image?: string };
}

export interface HomeRef {
  type: HomeType;
  id: string;
}

export interface EntryData {
  text: string;
  attachments: Attachment[];
  home: HomeRef | null;
  topics: string[];
  pinned: boolean;
  journal: boolean;
  deliverableId?: string | null;
}
export interface PageData {
  title: string;
  body: string;
  projectId: string | null;
  topics: string[];
  deliverableId?: string | null;
}
export interface ProjectData {
  name: string;
  goal: string;
  status: ProjectStatus;
  startDate: string | null;
  endDate: string | null;
  pinnedFilter: boolean;
}
export interface TaskData {
  title: string;
  notes: string;
  projectId: string | null;
  position: string;
  dueDate: string | null;
  doneAt: number | null;
  sourceEntryId: string | null;
  sourceMeetingId: string | null;
  pinned?: boolean;
}
export interface QuestionData {
  text: string;
  state: QuestionState;
  answerEntryId: string | null;
  projectId: string | null;
  sourceEntryId: string | null;
  lastTouched: number;
  deliverableId?: string | null;
}
export interface MeetingData {
  title: string;
  startsAt: string | null;
  kind: MeetingKind;
  projectId: string | null;
  personIds: string[];
  preparation: string;
  summary: string;
  followUps: string;
  deliverableId?: string | null;
  handledProposals?: string[];
}
export interface PersonData {
  name: string;
  howKnown: string;
  birthday: string | null;
  contact: string;
  notes: string;
  contexts: NotesContext[];
  needs?: string;
  plan?: string;
}
export interface ListData {
  name: string;
  kind: ListKind;
}
export interface ListItemData {
  text: string;
  listId: string;
  attachment: Attachment | null;
  forWhom: string | null;
  projectId: string | null;
  doneAt: number | null;
  sourceEntryId: string | null;
}
export interface HabitData {
  name: string;
  kind: HabitKind;
  unit: string;
  dailyTarget: number | null;
}
export interface CheckinData {
  habitId: string;
  date: string;
  value: number;
}
export interface DeliverableFeedback {
  date: string;
  from: string;
  entryId: string | null;
}
export interface DeliverableData {
  name: string;
  projectId: string | null;
  status: DeliverableStatus;
  deadline: string | null;
  docUrl: string | null;
  feedback: DeliverableFeedback[];
  sourceIds: string[];
}
export interface TopicData {
  name: string;
}

export interface NotesDataByType {
  entry: EntryData;
  page: PageData;
  project: ProjectData;
  task: TaskData;
  question: QuestionData;
  meeting: MeetingData;
  person: PersonData;
  list: ListData;
  listItem: ListItemData;
  habit: HabitData;
  checkin: CheckinData;
  deliverable: DeliverableData;
  topic: TopicData;
}

export interface NotesItemMeta {
  id: string;
  type: NotesType;
  createdAt: number;
  updatedAt: number;
  revision: number;
  seq: number;
  context: NotesContext | null;
  subcategory: string | null;
  private: boolean;
  conflict: boolean;
  archivedAt: number | null;
  deletedAt: number | null;
}

export type NotesItemOf<T extends NotesType> = NotesItemMeta & { type: T; data: NotesDataByType[T] };
export type NotesItem = { [T in NotesType]: NotesItemOf<T> }[NotesType];

export interface NotesChange {
  id: string;
  type: NotesType;
  baseRevision: number;
  context: NotesContext | null;
  subcategory: string | null;
  private: boolean;
  archivedAt: number | null;
  deletedAt: number | null;
  createdAt: number;
  data: Record<string, unknown>;
}

export const NOTES_CHANGE_STATUSES = ["accepted", "conflict", "purged", "rejected"] as const;
export type NotesChangeStatus = (typeof NOTES_CHANGE_STATUSES)[number];

export const TRASH_DAYS = 30;
export const QUIET_QUESTION_DAYS = 30;
export const STALE_PROJECT_DAYS = 14;
export const MAX_PINNED_PROJECTS = 5;
export const NOTES_TEXT_MAX = 100_000;
export const NOTES_TITLE_MAX = 300;
export const SYNC_BATCH_MAX = 500;

const DAY_MS = 86_400_000;

export function isNotesContext(value: unknown): value is NotesContext {
  return typeof value === "string" && (NOTES_CONTEXTS as readonly string[]).includes(value);
}

export function isNotesType(value: unknown): value is NotesType {
  return typeof value === "string" && (NOTES_TYPES as readonly string[]).includes(value);
}

export function isValidSubcategory(context: NotesContext | null, subcategory: string | null): boolean {
  if (subcategory === null) return true;
  if (context === null) return false;
  return NOTES_SUBCATEGORIES[context].includes(subcategory);
}

export function isInTrash(item: Pick<NotesItemMeta, "deletedAt">): boolean {
  return item.deletedAt !== null;
}

export function isPurgeDue(item: Pick<NotesItemMeta, "deletedAt">, now: number = Date.now()): boolean {
  return item.deletedAt !== null && now - item.deletedAt >= TRASH_DAYS * DAY_MS;
}

export function isQuietQuestion(question: QuestionData, now: number = Date.now()): boolean {
  return question.state === "open" && now - question.lastTouched >= QUIET_QUESTION_DAYS * DAY_MS;
}

export function isStaleProject(lastActivity: number, now: number = Date.now()): boolean {
  return now - lastActivity >= STALE_PROJECT_DAYS * DAY_MS;
}

export interface InheritSource {
  context: NotesContext | null;
  subcategory: string | null;
  private: boolean;
}

export function inheritFrom(parent: InheritSource | null, fallback: InheritSource): InheritSource {
  return parent ? { context: parent.context, subcategory: parent.subcategory, private: parent.private } : fallback;
}

export function itemTitle(item: NotesItem): string {
  switch (item.type) {
    case "entry":
      return firstLine(item.data.text);
    case "page":
    case "meeting":
    case "task":
      return item.data.title;
    case "question":
    case "listItem":
      return item.data.text;
    case "checkin":
      return item.data.date;
    default:
      return item.data.name;
  }
}

export function itemBody(item: NotesItem): string {
  switch (item.type) {
    case "entry":
      return item.data.text;
    case "page":
      return item.data.body;
    case "project":
      return item.data.goal;
    case "task":
      return item.data.notes;
    case "meeting":
      return [item.data.preparation, item.data.summary, item.data.followUps].join("\n");
    case "person":
      return [item.data.howKnown, item.data.notes, item.data.needs ?? "", item.data.plan ?? ""].join("\n");
    default:
      return "";
  }
}

export function firstLine(text: string): string {
  const line = text.split("\n").find((l) => l.trim().length > 0) ?? "";
  return line.trim().slice(0, NOTES_TITLE_MAX);
}
