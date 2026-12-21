import { describe, expect, test } from "bun:test";
import type { NotesItemOf } from "@backend/shared/notes";
import { addFeedback, groupByStatus, linkedCounts, normalizeDocUrl, projectDeliverables, removeFeedback } from "./deliverable-helpers";
import { entry, makeItem, project, toMap } from "./test-items";

const deliverable = (name: string, projectId: string, status: NotesItemOf<"deliverable">["data"]["status"], deadline: string | null = null) =>
  makeItem("deliverable", { name, projectId, status, deadline, docUrl: null, feedback: [], sourceIds: [] });

describe("deliverable helpers", () => {
  test("groups by status in order, sorted by deadline, skipping empty groups", () => {
    const a = deliverable("a", "p", "done");
    const b = deliverable("b", "p", "draft", "2026-03-01");
    const c = deliverable("c", "p", "draft", "2026-02-01");
    const groups = groupByStatus([a, b, c]);
    expect(groups.map((g) => g.status)).toEqual(["draft", "done"]);
    expect(groups[0]?.items.map((d) => d.data.name)).toEqual(["c", "b"]);
  });

  test("filters deliverables per project and ignores deleted", () => {
    const p = project("x");
    const mine = deliverable("m", p.id, "draft");
    const gone = deliverable("g", p.id, "draft");
    gone.deletedAt = 5;
    expect(projectDeliverables(toMap([p, mine, gone, deliverable("o", "other", "draft")]).values(), p.id)).toEqual([mine]);
  });

  test("counts linked items by kind", () => {
    const d = deliverable("d", "p", "draft");
    const linked = entry("hi");
    linked.data.deliverableId = d.id;
    const page = makeItem("page", { title: "t", body: "", projectId: null, topics: [], deliverableId: d.id });
    const counts = linkedCounts([linked, page, entry("other")], d.id);
    expect(counts).toEqual({ entries: 1, pages: 1, questions: 0, meetings: 0 });
  });

  test("feedback needs date and sender, newest first", () => {
    const one = addFeedback([], "2026-01-01", " Docent ");
    expect(one).toEqual([{ date: "2026-01-01", from: "Docent", entryId: null }]);
    expect(addFeedback(one, "", "x")).toEqual(one);
    expect(addFeedback(one, "2026-02-01", "Peer")[0]?.from).toBe("Peer");
    expect(removeFeedback(one, 0)).toEqual([]);
  });

  test("normalizes doc urls", () => {
    expect(normalizeDocUrl("")).toBeNull();
    expect(normalizeDocUrl("docs.google.com/x")).toBe("https://docs.google.com/x");
    expect(normalizeDocUrl("http://a.b")).toBe("http://a.b");
  });
});
