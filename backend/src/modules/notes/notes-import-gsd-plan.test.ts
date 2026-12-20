import { describe, expect, it } from "bun:test";
import { type GsdSnapshot, planGsdImport } from "./notes-import-gsd-plan";

const snapshot: GsdSnapshot = {
  categories: [
    { id: 1, name: "Minor", createdAt: "2026-01-01 10:00:00" },
    { id: 2, name: "Boodschappen", createdAt: "2026-01-02 10:00:00" },
  ],
  projects: [{ id: 5, categoryId: 1, name: "Sprint", sortOrder: 0, createdAt: "2026-01-03 10:00:00" }],
  tasks: [
    {
      id: 10,
      title: "Second",
      categoryId: 1,
      projectId: 5,
      dueDate: "2026-02-01",
      flagged: true,
      notes: "hello",
      position: 2,
      createdAt: "2026-01-04 10:00:00",
      completedAt: null,
    },
    {
      id: 11,
      title: "First",
      categoryId: 2,
      projectId: null,
      dueDate: null,
      flagged: false,
      notes: "",
      position: 1,
      createdAt: "2026-01-04 10:00:00",
      completedAt: "2026-01-05T10:00:00.000Z",
    },
  ],
  subtasks: [
    { taskId: 10, title: "b", done: true, position: 2 },
    { taskId: 10, title: "a", done: false, position: 1 },
  ],
};

describe("planGsdImport", () => {
  it("proposes mappings by name when there are no choices", () => {
    const plan = planGsdImport(snapshot, [], new Map(), true);
    const labels = plan.report.mappings.filter((m) => m.sourceId.startsWith("gsd:category"));
    expect(labels.map((m) => m.targetLabel)).toEqual(["project:college", "project:private"]);
  });

  it("maps categories to contexts and projects", () => {
    const plan = planGsdImport(
      snapshot,
      [
        { categoryId: 1, target: "context", context: "college" },
        { categoryId: 2, target: "project", context: "private" },
      ],
      new Map(),
      true,
    );
    const types = plan.changes.map((c) => c.type);
    expect(types.filter((t) => t === "project")).toHaveLength(2);
    const task = plan.changes.find((c) => c.data.title === "Second");
    expect(task?.context).toBe("college");
    expect(task?.data.pinned).toBe(true);
    expect(task?.data.dueDate).toBe("2026-02-01");
    expect(task?.data.notes).toBe("hello\n\n- [ ] a\n- [x] b");
    const gsdProject = plan.changes.find((c) => c.data.name === "Sprint");
    expect(task?.data.projectId).toBe(gsdProject?.id ?? "");
  });

  it("keeps order and completion time", () => {
    const plan = planGsdImport(snapshot, [], new Map(), true);
    const tasks = plan.changes.filter((c) => c.type === "task");
    expect(tasks.map((t) => t.data.title)).toEqual(["First", "Second"]);
    expect((tasks[0]?.data.position as string) < (tasks[1]?.data.position as string)).toBe(true);
    expect(tasks[0]?.data.doneAt).toBe(Date.parse("2026-01-05T10:00:00.000Z"));
    expect(tasks[0]?.data.projectId).not.toBeNull();
  });

  it("reuses ids from the source map and counts updates", () => {
    const first = planGsdImport(snapshot, [], new Map(), true);
    const map = new Map(first.sources.map((s) => [s.sourceId, s.itemId]));
    const second = planGsdImport(snapshot, [], map, true);
    expect(second.changes.map((c) => c.id)).toEqual(first.changes.map((c) => c.id));
    expect(second.report.updated).toBe(second.changes.length);
    expect(second.report.created).toBe(0);
    expect(first.report.created).toBe(first.changes.length);
  });
});
