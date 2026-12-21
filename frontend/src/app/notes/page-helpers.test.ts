import { describe, expect, test } from "bun:test";
import type { NotesVersion } from "@backend/types/notes";
import { copyPage, isSamePage, pageVersions, topicMembers, toggleId, versionPageData } from "./page-helpers";
import { entry, makeItem } from "./test-items";

const page = (title: string, topics: string[] = [], meta = {}) => makeItem("page", { title, body: "body", projectId: null, topics }, meta);

describe("page helpers", () => {
  test("topic members: entries and pages, newest first, no deleted", () => {
    const e = entry("een", { createdAt: 10 });
    e.data.topics = ["t1"];
    const p = page("twee", ["t1"], { createdAt: 20 });
    const gone = page("weg", ["t1"], { deletedAt: 1 });
    const other = page("andere", ["t2"]);
    expect(topicMembers([e, p, gone, other], "t1").map((m) => m.id)).toEqual([p.id, e.id]);
  });

  test("version list keeps pages, newest revision first", () => {
    const v = (revision: number): NotesVersion => ({ revision, baseRevision: 0, deviceId: "d", conflict: false, createdAt: revision, item: page("x") });
    expect(pageVersions([v(1), v(3), v(2)]).map((x) => x.revision)).toEqual([3, 2, 1]);
    expect(versionPageData(v(1))?.title).toBe("x");
  });

  test("compares pages and toggles ids", () => {
    const a = page("a").data;
    expect(isSamePage(a, { ...a })).toBe(true);
    expect(isSamePage(a, { ...a, body: "z" })).toBe(false);
    expect(toggleId(["a"], "b")).toEqual(["a", "b"]);
    expect(toggleId(["a", "b"], "a")).toEqual(["b"]);
  });

  test("copies a page as markdown", () => {
    const text = copyPage(page("Titel"), "Project X", ["Idee"]);
    expect(text.startsWith("# Titel\n\nbody")).toBe(true);
    expect(text).toContain("Project X");
    expect(text).toContain("Idee");
  });
});
