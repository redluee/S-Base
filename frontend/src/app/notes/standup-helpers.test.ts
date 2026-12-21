import { describe, expect, test } from "bun:test";
import { makeItem, project, task, toMap } from "./test-items";
import { markHandled, parseStandup, pendingProposals, proposeStandup, renderStandup, standupMarkdown, updateStandup } from "./standup-helpers";

const headings = { did: "Gedaan", will: "Ga ik doen", stuck: "Loop vast", solve: "Oplossen" };
const now = 10 * 86_400_000;
const day = 86_400_000;

describe("proposeStandup", () => {
  const p = project("Alpha");
  const items = [
    p,
    task("Klaar", p.id, "a", {}, now - 2 * day),
    task("Oud", p.id, "b", {}, now - 8 * day),
    task("Eerste", p.id, "c"),
    task("Tweede", p.id, "d"),
    makeItem("question", { text: "Hoe?", state: "open", answerEntryId: null, projectId: p.id, sourceEntryId: null, lastTouched: 5 }),
    makeItem("question", { text: "Beantwoord", state: "answered", answerEntryId: null, projectId: p.id, sourceEntryId: null, lastTouched: 5 }),
  ];

  test("proposes finished, top open and open questions", () => {
    const result = proposeStandup(toMap(items).values(), now, null);
    expect(result.map((r) => [r.section, r.text])).toEqual([
      ["did", "Klaar"],
      ["will", "Eerste"],
      ["stuck", "Hoe?"],
    ]);
  });

  test("restricts to a project", () => {
    expect(proposeStandup(items, now, "other")).toEqual([]);
  });
});

describe("render and parse", () => {
  test("round trips", () => {
    const lines = { did: ["A"], will: [], stuck: ["B", "C"], solve: [] };
    const md = renderStandup(lines, headings);
    expect(md).toBe("## Gedaan\n- A\n\n## Loop vast\n- B\n- C");
    expect(parseStandup(md, headings)).toEqual(lines);
  });

  test("keeps text outside the sections when lines change", () => {
    const summary = "Vrije notitie\n\n## Gedaan\n- A\n\n## Iets anders\n- los punt";
    const lines = parseStandup(summary, headings);
    const next = { ...lines, will: ["B"] };
    const out = updateStandup(summary, next, headings);
    expect(out).toContain("Vrije notitie");
    expect(out).toContain("## Iets anders\n- los punt");
    expect(parseStandup(out, headings)).toEqual(next);
  });

  test("markdown has a title", () => {
    expect(standupMarkdown("Stand-up", "## X\n- a")).toBe("# Stand-up\n\n## X\n- a\n");
  });
});

describe("handled proposals", () => {
  const proposals = [
    { key: "did-1", section: "did" as const, text: "A" },
    { key: "stuck-2", section: "stuck" as const, text: "B" },
    { key: "will-3", section: "will" as const, text: "C" },
  ];
  const lines = { did: [], will: ["C"], stuck: [], solve: [] };

  test("markHandled appends once", () => {
    expect(markHandled(undefined, "a")).toEqual(["a"]);
    expect(markHandled(["a"], "a")).toEqual(["a"]);
    expect(markHandled(["a"], "b")).toEqual(["a", "b"]);
  });

  test("handled and already-listed proposals stay hidden after reload", () => {
    expect(pendingProposals(proposals, undefined, lines).map((p) => p.key)).toEqual(["did-1", "stuck-2"]);
    expect(pendingProposals(proposals, ["did-1"], lines).map((p) => p.key)).toEqual(["stuck-2"]);
  });
});
