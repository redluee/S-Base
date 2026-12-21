import {
  ATTACHMENT_KINDS,
  DELIVERABLE_STATUSES,
  HABIT_KINDS,
  HOME_TYPES,
  isValidSubcategory,
  LIST_KINDS,
  MEETING_KINDS,
  NOTES_CONTEXTS,
  NOTES_TEXT_MAX,
  NOTES_TITLE_MAX,
  type NotesChange,
  type NotesType,
  PROJECT_STATUSES,
  QUESTION_STATES,
} from "../../shared/notes";
import { ValidationError } from "../../utils/errors";

const INVALID = Symbol("invalid");
type Result = unknown | typeof INVALID;
type Check = (value: unknown) => Result;
interface Field {
  check: Check;
  optional?: boolean;
}

const ID_MAX = 100;
const URL_MAX = 2000;
const SHORT_MAX = 40;
const LIST_MAX = 500;

const str =
  (max: number): Check =>
  (v) =>
    typeof v === "string" && v.length <= max ? v : INVALID;
const nullable =
  (check: Check): Check =>
  (v) =>
    v === null ? null : check(v);
const bool: Check = (v) => (typeof v === "boolean" ? v : INVALID);
const num: Check = (v) => (typeof v === "number" && Number.isFinite(v) ? v : INVALID);
const oneOf =
  (values: readonly string[]): Check =>
  (v) =>
    typeof v === "string" && values.includes(v) ? v : INVALID;
const arrayOf =
  (check: Check, max = LIST_MAX): Check =>
  (v) => {
    if (!Array.isArray(v) || v.length > max) return INVALID;
    const out: unknown[] = [];
    for (const entry of v) {
      const value = check(entry);
      if (value === INVALID) return INVALID;
      out.push(value);
    }
    return out;
  };
const req = (check: Check): Field => ({ check });
const opt = (check: Check): Field => ({ check, optional: true });

function objectOf(fields: Record<string, Field>): Check {
  return (v) => {
    if (typeof v !== "object" || v === null || Array.isArray(v)) return INVALID;
    const source = v as Record<string, unknown>;
    const out: Record<string, unknown> = {};
    for (const [key, field] of Object.entries(fields)) {
      if (!(key in source) || source[key] === undefined) {
        if (field.optional) continue;
        return INVALID;
      }
      const value = field.check(source[key]);
      if (value === INVALID) return INVALID;
      out[key] = value;
    }
    return out;
  };
}

const id = str(ID_MAX);
const nid = nullable(id);
const title = str(NOTES_TITLE_MAX);
const text = str(NOTES_TEXT_MAX);
const short = str(SHORT_MAX);
const nshort = nullable(short);
const ntime = nullable(num);

const attachment = objectOf({
  kind: req(oneOf(ATTACHMENT_KINDS)),
  url: req(str(URL_MAX)),
  name: opt(title),
  hash: opt(str(128)),
  size: opt(num),
  mime: opt(str(200)),
  preview: opt(objectOf({ title: opt(title), description: opt(text), image: opt(str(URL_MAX)) })),
});

const schemas: Record<NotesType, Check> = {
  entry: objectOf({
    text: req(text),
    attachments: req(arrayOf(attachment, 100)),
    home: req(nullable(objectOf({ type: req(oneOf(HOME_TYPES)), id: req(id) }))),
    topics: req(arrayOf(id)),
    pinned: req(bool),
    journal: req(bool),
    deliverableId: opt(nid),
  }),
  page: objectOf({
    title: req(title),
    body: req(text),
    projectId: req(nid),
    topics: req(arrayOf(id)),
    deliverableId: opt(nid),
  }),
  project: objectOf({
    name: req(title),
    goal: req(text),
    status: req(oneOf(PROJECT_STATUSES)),
    startDate: req(nshort),
    endDate: req(nshort),
    pinnedFilter: req(bool),
  }),
  task: objectOf({
    title: req(title),
    notes: req(text),
    projectId: req(nid),
    position: req(str(ID_MAX)),
    dueDate: req(nshort),
    doneAt: req(ntime),
    sourceEntryId: req(nid),
    sourceMeetingId: req(nid),
    pinned: opt(bool),
  }),
  question: objectOf({
    text: req(text),
    state: req(oneOf(QUESTION_STATES)),
    answerEntryId: req(nid),
    projectId: req(nid),
    sourceEntryId: req(nid),
    lastTouched: req(num),
    deliverableId: opt(nid),
  }),
  meeting: objectOf({
    title: req(title),
    startsAt: req(nshort),
    kind: req(oneOf(MEETING_KINDS)),
    projectId: req(nid),
    personIds: req(arrayOf(id)),
    preparation: req(text),
    summary: req(text),
    followUps: req(text),
    deliverableId: opt(nid),
    handledProposals: opt(arrayOf(short)),
  }),
  person: objectOf({
    name: req(title),
    howKnown: req(text),
    birthday: req(nshort),
    contact: req(text),
    notes: req(text),
    contexts: req(arrayOf(oneOf(NOTES_CONTEXTS), NOTES_CONTEXTS.length)),
    needs: opt(text),
    plan: opt(text),
  }),
  list: objectOf({ name: req(title), kind: req(oneOf(LIST_KINDS)) }),
  listItem: objectOf({
    text: req(text),
    listId: req(id),
    attachment: req(nullable(attachment)),
    forWhom: req(nullable(title)),
    projectId: req(nid),
    doneAt: req(ntime),
    sourceEntryId: req(nid),
  }),
  habit: objectOf({
    name: req(title),
    kind: req(oneOf(HABIT_KINDS)),
    unit: req(short),
    dailyTarget: req(nullable(num)),
  }),
  checkin: objectOf({ habitId: req(id), date: req(short), value: req(num) }),
  deliverable: objectOf({
    name: req(title),
    projectId: req(nid),
    status: req(oneOf(DELIVERABLE_STATUSES)),
    deadline: req(nshort),
    docUrl: req(nullable(str(URL_MAX))),
    feedback: req(arrayOf(objectOf({ date: req(short), from: req(title), entryId: req(nid) }))),
    sourceIds: req(arrayOf(id)),
  }),
  topic: objectOf({ name: req(title) }),
};

export function validateChange(change: NotesChange): NotesChange {
  const data = schemas[change.type]?.(change.data);
  if (data === undefined || data === INVALID || !isValidSubcategory(change.context, change.subcategory)) {
    throw new ValidationError("notes.invalidItem", { id: change.id });
  }
  return { ...change, data: data as Record<string, unknown> };
}
