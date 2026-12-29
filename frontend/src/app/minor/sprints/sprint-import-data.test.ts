import { describe, expect, it } from "bun:test";
import { readImportFile } from "./sprint-import-data";

describe("readImportFile", () => {
  it("reads one sprint, a wrapped sprint and the exported archive", () => {
    const one = { sprintNumber: "1", name: "Sprint 1", stories: [] };
    const two = { sprintNumber: 2, stories: [] };
    expect(readImportFile(JSON.stringify(one))).toEqual({
      kind: "sprints",
      sprints: [{ data: one, sprintNumber: "1", name: "Sprint 1" }],
    });
    expect(readImportFile(JSON.stringify({ sprint: one }))).toMatchObject({ sprints: [{ sprintNumber: "1" }] });
    expect(readImportFile(JSON.stringify([one, two]))).toMatchObject({
      sprints: [{ name: "Sprint 1" }, { sprintNumber: "2", name: "2" }],
    });
  });

  it("recognises a single story and rejects anything else", () => {
    expect(readImportFile('{"storyTypeCode":"US","title":"x"}')).toEqual({ kind: "story" });
    for (const text of ["", "{", "[]", "3", "null", "[1]", '["a"]']) {
      expect(readImportFile(text)).toEqual({ kind: "invalid" });
    }
  });
});
