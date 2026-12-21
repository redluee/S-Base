import type { NotesChange } from "../../shared/notes";
import type { NotesGsdCategoryChoice, NotesImportMapping } from "../../types/notes";
import {
  buildReport,
  contextMapping,
  guessContext,
  IdAllocator,
  type ImportPlan,
  makeChange,
  type SourceMap,
} from "./notes-import-common";

export interface GsdSnapshot {
  categories: { id: number; name: string; createdAt: string }[];
  projects: { id: number; categoryId: number; name: string; sortOrder: number; createdAt: string }[];
  tasks: {
    id: number;
    title: string;
    categoryId: number | null;
    projectId: number | null;
    dueDate: string | null;
    flagged: boolean;
    notes: string;
    position: number;
    createdAt: string;
    completedAt: string | null;
  }[];
  subtasks: { taskId: number; title: string; done: boolean; position: number }[];
}

export function positionKey(index: number): string {
  return String(index + 1).padStart(8, "0");
}

export function proposeChoices(snapshot: GsdSnapshot): NotesGsdCategoryChoice[] {
  return snapshot.categories.map((category) => ({
    categoryId: category.id,
    target: "project",
    context: guessContext(category.name).context,
  }));
}

function timeOf(value: string, fallback: number): number {
  const parsed = Date.parse(value.includes("T") || value.includes("Z") ? value : `${value.replace(" ", "T")}Z`);
  return Number.isNaN(parsed) ? fallback : parsed;
}

function checklist(items: GsdSnapshot["subtasks"]): string {
  return [...items]
    .sort((a, b) => a.position - b.position)
    .map((item) => `- [${item.done ? "x" : " "}] ${item.title}`)
    .join("\n");
}

export function planGsdImport(
  snapshot: GsdSnapshot,
  choices: NotesGsdCategoryChoice[],
  existing: SourceMap,
  dryRun: boolean,
  now: number = Date.now(),
): ImportPlan {
  const ids = new IdAllocator(existing);
  const changes: NotesChange[] = [];
  const mappings: NotesImportMapping[] = [];
  const proposed = new Map(proposeChoices(snapshot).map((c) => [c.categoryId, c]));
  const chosen = new Map(choices.map((c) => [c.categoryId, c]));
  const resolved = new Map(
    snapshot.categories.map((c) => {
      const choice = chosen.get(c.id) ?? proposed.get(c.id);
      return [c.id, choice ?? { categoryId: c.id, target: "project" as const, context: null }];
    }),
  );
  const categoryProject = new Map<number, string>();
  const projectItem = new Map<number, string>();
  const subcategoryOf = (name: string, context: string | null) => {
    const guess = guessContext(name);
    return guess.context === context ? guess.subcategory : null;
  };

  for (const category of snapshot.categories) {
    const choice = resolved.get(category.id);
    if (!choice) continue;
    const sourceId = `gsd:category:${category.id}`;
    mappings.push(contextMapping(sourceId, category.name, choice.target, choice.context));
    if (choice.target !== "project") continue;
    const id = ids.allocate(sourceId);
    categoryProject.set(category.id, id);
    changes.push(
      makeChange({
        id,
        type: "project",
        context: choice.context,
        subcategory: subcategoryOf(category.name, choice.context),
        createdAt: timeOf(category.createdAt, now),
        data: {
          name: category.name,
          goal: "",
          status: "active",
          startDate: null,
          endDate: null,
          pinnedFilter: false,
        },
      }),
    );
  }

  for (const project of snapshot.projects) {
    const choice = resolved.get(project.categoryId);
    if (!choice) continue;
    const sourceId = `gsd:project:${project.id}`;
    if (choice.target === "project") {
      const parent = categoryProject.get(project.categoryId);
      if (parent) projectItem.set(project.id, parent);
      continue;
    }
    const id = ids.allocate(sourceId);
    projectItem.set(project.id, id);
    mappings.push({ sourceId, sourceLabel: project.name, targetType: "project", targetLabel: project.name });
    changes.push(
      makeChange({
        id,
        type: "project",
        context: choice.context,
        subcategory: null,
        createdAt: timeOf(project.createdAt, now),
        data: {
          name: project.name,
          goal: "",
          status: "active",
          startDate: null,
          endDate: null,
          pinnedFilter: false,
        },
      }),
    );
  }

  const subtasksByTask = new Map<number, GsdSnapshot["subtasks"]>();
  for (const sub of snapshot.subtasks) subtasksByTask.set(sub.taskId, [...(subtasksByTask.get(sub.taskId) ?? []), sub]);
  const ordered = [...snapshot.tasks].sort((a, b) => a.position - b.position || a.id - b.id);
  const warnings: string[] = [];
  let orphaned = 0;

  ordered.forEach((task, index) => {
    const choice = task.categoryId === null ? undefined : resolved.get(task.categoryId);
    if (task.categoryId !== null && !choice) orphaned += 1;
    const projectId =
      (task.projectId !== null ? projectItem.get(task.projectId) : undefined) ??
      (task.categoryId !== null ? categoryProject.get(task.categoryId) : undefined) ??
      null;
    const checks = checklist(subtasksByTask.get(task.id) ?? []);
    const notes = [task.notes.trim(), checks].filter((part) => part.length > 0).join("\n\n");
    changes.push(
      makeChange({
        id: ids.allocate(`gsd:task:${task.id}`),
        type: "task",
        context: choice?.context ?? "private",
        subcategory: null,
        createdAt: timeOf(task.createdAt, now),
        data: {
          title: task.title,
          notes,
          projectId,
          position: positionKey(index),
          dueDate: task.dueDate,
          doneAt: task.completedAt ? timeOf(task.completedAt, now) : null,
          sourceEntryId: null,
          sourceMeetingId: null,
          pinned: task.flagged,
        },
      }),
    );
  });
  if (orphaned > 0) warnings.push(`notes.import.gsdUnmappedCategory:${orphaned}`);

  return {
    changes,
    sources: ids.sources,
    report: buildReport(changes, ids.existing, { mappings, unfit: [], warnings }, dryRun),
  };
}
