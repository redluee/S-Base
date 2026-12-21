import { expect, test } from "bun:test";
import type { NotesItem } from "@backend/shared/notes";
import { projectPages } from "./knowledge-helpers";

const page = (id: string, projectId: string | null, updatedAt: number) =>
  ({ id, type: "page", updatedAt, createdAt: 0, deletedAt: null, archivedAt: null, data: { title: id, body: "", projectId, topics: [] } }) as unknown as NotesItem;

test("projectPages keeps the project's pages, newest first", () => {
  const result = projectPages([page("a", "p", 1), page("b", "q", 5), page("c", "p", 3)], "p");
  expect(result.map((p) => p.id)).toEqual(["c", "a"]);
});
