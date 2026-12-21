import type { NotesChange, NotesContext, ProjectStatus } from "../../shared/notes";
import { isNotesContext } from "../../shared/notes";
import type { NotesImportMapping } from "../../types/notes";
import {
  buildReport,
  contextMapping,
  guessContext,
  IdAllocator,
  type ImportPlan,
  makeChange,
  type SourceMap,
} from "./notes-import-common";
import {
  frontmatterTags,
  inlineTags,
  openCheckboxes,
  parseCreated,
  parseFrontmatter,
  rewriteWikilinks,
  uniqueTags,
} from "./notes-import-obsidian-parse";
import { positionKey } from "./notes-import-gsd-plan";
import {
  rewriteFileReferences,
  type StoredFiles,
  summarizeAttachments,
  type VaultFile,
} from "./notes-import-obsidian-files";

export type { VaultFile } from "./notes-import-obsidian-files";

const DAILY = /^\d{4}-\d{2}-\d{2}$/;
const TYPE_ALIASES: Record<string, "meeting" | "person" | "project" | "page" | "entry"> = {
  meeting: "meeting",
  vergadering: "meeting",
  person: "person",
  persoon: "person",
  project: "project",
  page: "page",
  note: "page",
  notitie: "page",
  entry: "entry",
};

function statusOf(value: string | undefined): ProjectStatus {
  const v = (value ?? "").toLowerCase();
  if (/pause|gepauzeerd|hold|wacht/.test(v)) return "paused";
  if (/done|afgerond|klaar|complete|finished/.test(v)) return "done";
  return "active";
}

export function vaultFiles(files: VaultFile[]): { notes: VaultFile[]; others: VaultFile[] } {
  const clean = files
    .map((f) => ({ ...f, path: f.path.replace(/\\/g, "/").replace(/^\/+/, "") }))
    .filter((f) => !f.path.endsWith("/"));
  const marker = clean.map((f) => f.path.split("/")).find((parts) => parts.includes(".obsidian"));
  const prefix = marker ? marker.slice(0, marker.indexOf(".obsidian")).join("/") : "";
  const inside = clean
    .filter((f) => prefix === "" || f.path.startsWith(`${prefix}/`))
    .map((f) => ({ path: prefix === "" ? f.path : f.path.slice(prefix.length + 1), bytes: f.bytes }))
    .filter((f) => f.path.length > 0 && !f.path.split("/").some((part) => part.startsWith(".")));
  return {
    notes: inside.filter((f) => f.path.toLowerCase().endsWith(".md")),
    others: inside.filter((f) => !f.path.toLowerCase().endsWith(".md")),
  };
}

interface Draft {
  path: string;
  name: string;
  folder: string;
  id: string;
  body: string;
  type: "meeting" | "person" | "project" | "page" | "entry";
  fm: Map<string, string[]>;
  daily: boolean;
  createdAt: number;
  tags: string[];
  context: NotesContext | null;
  subcategory: string | null;
}

export function planObsidianImport(
  files: VaultFile[],
  existing: SourceMap,
  dryRun: boolean,
  now: number = Date.now(),
  stored: StoredFiles = new Map(),
): ImportPlan {
  const { notes, others } = vaultFiles(files);
  const ids = new IdAllocator(existing);
  const decoder = new TextDecoder();
  const unfit: { sourceId: string; reason: string }[] = [];
  const folders = new Map<string, NotesImportMapping>();
  const drafts: Draft[] = [];

  for (const file of [...notes].sort((a, b) => a.path.localeCompare(b.path))) {
    const parsed = parseFrontmatter(decoder.decode(file.bytes));
    const parts = file.path.split("/");
    const name = (parts[parts.length - 1] ?? "").replace(/\.md$/i, "");
    const folder = parts.length > 1 ? (parts[0] ?? "") : "";
    const sourceId = `obsidian:note:${file.path}`;
    const first = (key: string) => parsed.frontmatter.get(key)?.[0];
    const daily = DAILY.test(name);
    const rawType = (first("type") ?? "").trim().toLowerCase();
    let type = TYPE_ALIASES[rawType] ?? "page";
    if (rawType && !TYPE_ALIASES[rawType]) unfit.push({ sourceId, reason: `notes.import.unknownType:${rawType}` });
    if (daily) type = "entry";
    const guess = guessContext(folder);
    const declared = (first("context") ?? "").toLowerCase();
    const context = daily ? null : isNotesContext(declared) ? declared : guess.context;
    const subcategory = !daily && context === guess.context && !isNotesContext(declared) ? guess.subcategory : null;
    const mappingKey = folder || "(root)";
    if (!folders.has(mappingKey))
      folders.set(mappingKey, contextMapping(`obsidian:folder:${mappingKey}`, mappingKey, "context", guess.context));
    drafts.push({
      path: file.path,
      name,
      folder,
      id: ids.allocate(sourceId),
      body: parsed.body,
      type,
      fm: parsed.frontmatter,
      daily,
      createdAt: daily ? parseCreated(name, now) : parseCreated(first("created"), now),
      tags: uniqueTags([...frontmatterTags(parsed), ...inlineTags(parsed.body)]),
      context,
      subcategory,
    });
  }

  const byName = new Map<string, string>();
  for (const d of drafts) {
    const key = d.name.toLowerCase();
    if (!byName.has(key)) byName.set(key, d.id);
    byName.set(d.path.replace(/\.md$/i, "").toLowerCase(), d.id);
  }
  const changes: NotesChange[] = [];
  let unresolved = 0;
  let taskCounter = 0;

  const topicNames = uniqueTags(drafts.flatMap((d) => d.tags)).sort((a, b) => a.localeCompare(b));
  for (const name of topicNames) {
    changes.push(
      makeChange({
        id: ids.allocate(`obsidian:topic:${name.toLowerCase()}`),
        type: "topic",
        context: null,
        createdAt: now,
        data: { name },
      }),
    );
  }

  for (const d of drafts) {
    const withFiles = rewriteFileReferences(d.body, d.path, others, stored);
    const links = rewriteWikilinks(withFiles.text, (key) => byName.get(key));
    unresolved += links.unresolved;
    const text = links.text;
    const base = { id: d.id, context: d.context, subcategory: d.subcategory, createdAt: d.createdAt };
    const first = (key: string) => d.fm.get(key)?.[0] ?? "";
    switch (d.type) {
      case "entry":
        changes.push(
          makeChange({
            ...base,
            type: "entry",
            private: d.daily,
            data: {
              text,
              attachments: withFiles.attachments,
              home: null,
              topics: d.tags,
              pinned: false,
              journal: d.daily,
            },
          }),
        );
        break;
      case "meeting":
        changes.push(
          makeChange({
            ...base,
            type: "meeting",
            data: {
              title: first("title") || d.name,
              startsAt: first("date") || new Date(d.createdAt).toISOString(),
              kind: "normal",
              projectId: null,
              personIds: [],
              preparation: "",
              summary: text,
              followUps: "",
            },
          }),
        );
        break;
      case "person":
        changes.push(
          makeChange({
            ...base,
            type: "person",
            data: {
              name: first("name") || d.name,
              howKnown: first("relation") || "",
              birthday: /^\d{4}-\d{2}-\d{2}$/.test(first("birthday")) ? first("birthday") : null,
              contact: "",
              notes: text,
              contexts: d.context ? [d.context] : [],
            },
          }),
        );
        break;
      case "project":
        changes.push(
          makeChange({
            ...base,
            type: "project",
            data: {
              name: first("name") || d.name,
              goal: text,
              status: statusOf(first("status")),
              startDate: new Date(d.createdAt).toISOString().slice(0, 10),
              endDate: null,
              pinnedFilter: false,
            },
          }),
        );
        break;
      default:
        changes.push(
          makeChange({
            ...base,
            type: "page",
            data: { title: d.name, body: text, projectId: null, topics: d.tags },
          }),
        );
    }
    for (const task of openCheckboxes(d.body)) {
      const link = `[${d.name}](notes:${d.id})`;
      const asEntry = d.type === "entry";
      const asMeeting = d.type === "meeting";
      changes.push(
        makeChange({
          id: ids.allocate(`obsidian:task:${d.path}#${taskCounter}`),
          type: "task",
          context: d.context,
          subcategory: d.subcategory,
          private: d.daily,
          createdAt: d.createdAt,
          data: {
            title: task.title,
            notes: asEntry || asMeeting ? "" : link,
            projectId: d.type === "project" ? d.id : null,
            position: positionKey(taskCounter),
            dueDate: task.dueDate,
            doneAt: null,
            sourceEntryId: asEntry ? d.id : null,
            sourceMeetingId: asMeeting ? d.id : null,
          },
        }),
      );
      taskCounter += 1;
    }
  }

  const attached = summarizeAttachments(drafts, others, stored, dryRun);
  const warnings = unresolved > 0 ? [`notes.import.unresolvedLinks:${unresolved}`] : [];
  const extra = {
    mappings: [...folders.values()],
    unfit: [...unfit, ...attached.unfit],
    warnings: [...warnings, ...attached.warnings],
    attachmentsStored: attached.attachmentsStored,
    unreferencedFiles: attached.unreferencedFiles,
  };

  return {
    changes,
    sources: ids.sources,
    report: buildReport(changes, ids.existing, extra, dryRun),
  };
}
