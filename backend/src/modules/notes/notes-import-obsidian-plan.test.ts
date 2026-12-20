import { describe, expect, it } from "bun:test";
import { amsterdamNoon, parseFrontmatter } from "./notes-import-obsidian-parse";
import { planObsidianImport, type VaultFile } from "./notes-import-obsidian-plan";

const enc = new TextEncoder();
const file = (path: string, text: string): VaultFile => ({ path, bytes: enc.encode(text) });

const vault: VaultFile[] = [
  file("MyVault/.obsidian/app.json", "{}"),
  file("MyVault/.trash/old.md", "gone"),
  file("MyVault/Daily/2026-03-01.md", "Dag\n- [ ] bel iemand 📅 2026-03-05\n- [x] klaar #dagelijks"),
  file(
    "MyVault/College Minor/Plan.md",
    "---\nType: Project\nStatus: paused\nTags: [alpha, Beta]\n---\nDoel [[Anna|collega]]",
  ),
  file("MyVault/College Minor/Anna.md", "---\ntype: persoon\n---\nKent mij van [[Plan#intro]] en [[Missing]]"),
  file("MyVault/Zzp/Overleg.md", "---\nTYPE: meeting\ncreated: 2026-04-02\n---\nBesproken\n- [ ] mail sturen"),
  file("MyVault/Zzp/Odd.md", "---\ntype: recipe\ntags: a, b\n---\nTekst #beta"),
  file("MyVault/Zzp/photo.png", "x"),
];

describe("planObsidianImport", () => {
  const plan = planObsidianImport(vault, new Map(), true, 1_000);
  const byName = (name: string) => plan.changes.find((c) => (c.data.title ?? c.data.name) === name);

  it("ignores dot folders and finds the vault root", () => {
    expect(plan.sources.some((s) => s.sourceId.includes(".trash"))).toBe(false);
    expect(plan.sources.some((s) => s.sourceId === "obsidian:note:Daily/2026-03-01.md")).toBe(true);
  });

  it("turns daily notes into private journal entries at noon", () => {
    const entry = plan.changes.find((c) => c.type === "entry");
    expect(entry?.private).toBe(true);
    expect(entry?.context).toBeNull();
    expect(entry?.data.journal).toBe(true);
    expect(entry?.createdAt).toBe(Date.UTC(2026, 2, 1, 11));
    const task = plan.changes.find((c) => c.type === "task" && c.data.title === "bel iemand");
    expect(task?.data.sourceEntryId).toBe(entry?.id ?? "");
    expect(task?.data.dueDate).toBe("2026-03-05");
    expect(plan.changes.filter((c) => c.type === "task")).toHaveLength(2);
  });

  it("types notes case-insensitively and maps fields", () => {
    expect(byName("Plan")?.type).toBe("project");
    expect(byName("Plan")?.data.status).toBe("paused");
    expect(byName("Plan")?.context).toBe("college");
    expect(byName("Plan")?.subcategory).toBe("minor");
    expect(byName("Anna")?.type).toBe("person");
    expect(byName("Overleg")?.type).toBe("meeting");
    expect(byName("Overleg")?.context).toBe("zzp");
  });

  it("lists unknown types as unfit pages", () => {
    expect(byName("Odd")?.type).toBe("page");
    expect(plan.report.unfit).toEqual([
      { sourceId: "obsidian:note:Zzp/Odd.md", reason: "notes.import.unknownType:recipe" },
    ]);
  });

  it("resolves wikilinks and counts unresolved ones", () => {
    const plan2 = plan.changes.find((c) => c.type === "person");
    const project = byName("Plan");
    expect(project?.data.goal).toBe(`Doel [collega](notes:${plan2?.id})`);
    expect(plan2?.data.notes).toBe(`Kent mij van [Plan](notes:${project?.id}) en Missing`);
    expect(plan.report.warnings).toContain("notes.import.unresolvedLinks:1");
  });

  it("creates one topic per unique tag", () => {
    const topics = plan.changes.filter((c) => c.type === "topic").map((c) => c.data.name);
    expect(topics.sort()).toEqual(["a", "alpha", "b", "Beta", "dagelijks"].sort());
    expect(byName("Odd")?.data.topics).toEqual(["a", "b", "beta"]);
  });

  it("counts attachments and reports folder mappings", () => {
    expect(plan.report.warnings).toContain("notes.import.attachmentsPending:1");
    expect(plan.report.mappings.map((m) => m.targetLabel).sort()).toEqual([
      "context:college",
      "context:private",
      "context:zzp",
    ]);
  });

  it("is idempotent through the source map", () => {
    const map = new Map(plan.sources.map((s) => [s.sourceId, s.itemId]));
    const again = planObsidianImport(vault, map, true, 1_000);
    expect(again.changes.map((c) => c.id)).toEqual(plan.changes.map((c) => c.id));
    expect(again.report.updated).toBe(again.changes.length);
  });
});

describe("obsidian parsing helpers", () => {
  it("handles summer time", () => {
    expect(amsterdamNoon("2026-07-01")).toBe(Date.UTC(2026, 6, 1, 10));
  });
  it("parses yaml lists", () => {
    const parsed = parseFrontmatter("---\nTags:\n  - x\n  - y\n---\nbody");
    expect(parsed.frontmatter.get("tags")).toEqual(["x", "y"]);
    expect(parsed.body).toBe("body");
  });
});
