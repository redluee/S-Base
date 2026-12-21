import { and, asc, eq, inArray, isNull } from "drizzle-orm";
import db from "../../db/client";
import { todoCategories, todoProjects, todoSubtasks, todoTasks } from "../../db/schema";
import type { NotesGsdCategoryChoice } from "../../types/notes";
import type { NotesImportResult } from "../../types/notes-import";
import { applyImportPlan, loadSourceMap } from "./notes-import-apply";
import { type GsdSnapshot, planGsdImport } from "./notes-import-gsd-plan";
import type { NotesSync } from "./notes-sync";

export class NotesImportGsd {
  constructor(private readonly sync: NotesSync) {}

  run(userId: number, choices: NotesGsdCategoryChoice[], dryRun: boolean): NotesImportResult {
    const plan = planGsdImport(this.load(userId), choices, loadSourceMap(userId, "gsd"), dryRun);
    return applyImportPlan(this.sync, userId, "gsd", plan);
  }

  private load(userId: number): GsdSnapshot {
    const categories = db
      .select()
      .from(todoCategories)
      .where(eq(todoCategories.userId, userId))
      .orderBy(asc(todoCategories.sortOrder), asc(todoCategories.id))
      .all();
    const projects = db
      .select()
      .from(todoProjects)
      .where(eq(todoProjects.userId, userId))
      .orderBy(asc(todoProjects.sortOrder), asc(todoProjects.id))
      .all();
    const tasks = db
      .select()
      .from(todoTasks)
      .where(and(eq(todoTasks.userId, userId), isNull(todoTasks.deletedAt)))
      .all();
    const taskIds = tasks.map((task) => task.id);
    const subtasks = taskIds.length
      ? db.select().from(todoSubtasks).where(inArray(todoSubtasks.taskId, taskIds)).all()
      : [];
    return {
      categories: categories.map((c) => ({ id: c.id, name: c.name, createdAt: c.createdAt })),
      projects: projects.map((p) => ({
        id: p.id,
        categoryId: p.categoryId,
        name: p.name,
        sortOrder: p.sortOrder,
        createdAt: p.createdAt,
      })),
      tasks: tasks.map((task) => ({
        id: task.id,
        title: task.title,
        categoryId: task.categoryId,
        projectId: task.projectId,
        dueDate: task.dueDate,
        flagged: task.flagged,
        notes: task.notes,
        position: task.position,
        createdAt: task.createdAt,
        completedAt: task.completedAt,
      })),
      subtasks: subtasks.map((s) => ({ taskId: s.taskId, title: s.title, done: s.done, position: s.position })),
    };
  }
}
