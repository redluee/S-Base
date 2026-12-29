import { beforeEach, describe, expect, it } from "bun:test";
import { setupTestDb } from "../../test-utils";
import { MinorService } from "./index";

describe("MinorEvaluations", () => {
  let minor: MinorService;
  let adminId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    minor = new MinorService();
  });

  it("sets learning outcomes to V in self-evaluations when a story becomes done", () => {
    const sprint = minor.sprints.create(adminId, { sprintNumber: "1", name: "Sprint 1", startDate: "2026-09-07" });
    const story = minor.stories.create(adminId, sprint.id, {
      storyTypeCode: "US",
      title: "Story",
      learningOutcomes: [1, 3],
    });

    const levels = () =>
      Object.fromEntries(
        minor.sprints.getById(sprint.id, adminId)!.selfEvaluations.map((e) => [e.learningOutcome, e.level]),
      );
    expect(levels()[1]).toBe("-");

    minor.stories.update(story.id, adminId, { status: "done" });
    expect(levels()[1]).toBe("V");
    expect(levels()[3]).toBe("V");
    expect(levels()[2]).toBe("-");

    minor.evaluations.saveSelfEvaluations(sprint.id, adminId, [{ learningOutcome: 1, level: "NV" }]);
    minor.stories.update(story.id, adminId, { title: "Renamed" });
    expect(levels()[1]).toBe("NV");
  });

  it("sets level to 'V' without touching argumentation when stories are completed", () => {
    const sprint = minor.sprints.create(adminId, {
      startDate: "2026-09-01",
    });

    minor.stories.create(adminId, sprint.id, {
      title: "Realized Story",
      learningOutcomes: [1, 2],
      status: "done",
      evidence: [{ type: "github", title: "PR #10", url: "https://github.com/example/pr/10" }],
    });

    const full = minor.sprints.getById(sprint.id, adminId);
    expect(full).not.toBeNull();
    const eval1 = full?.selfEvaluations.find((e) => e.learningOutcome === 1);
    const eval2 = full?.selfEvaluations.find((e) => e.learningOutcome === 2);
    const eval3 = full?.selfEvaluations.find((e) => e.learningOutcome === 3);

    // Level becomes 'V' for covered LUs; argumentation stays empty until explicitly generated
    expect(eval1?.level).toBe("V");
    expect(eval1?.argumentation).toBe("");
    expect(eval2?.level).toBe("V");
    expect(eval2?.argumentation).toBe("");
    expect(eval3?.level).toBe("-");
    expect(eval3?.argumentation).toBe("");

    const generated = minor.drafts.autoGenerate(sprint.id, adminId);
    const gen1 = generated.find((e) => e.learningOutcome === 1);
    expect(gen1?.level).toBe("V");
    expect(gen1?.argumentation).toContain("Voltooide stories voor LU 1:");
  });

  it("keeps a level that was set by hand when a done story is edited", () => {
    const sprint = minor.sprints.create(adminId, { startDate: "2026-09-07" });
    const story = minor.stories.create(adminId, sprint.id, { title: "Done", learningOutcomes: [1], status: "done" });
    minor.evaluations.saveSelfEvaluations(sprint.id, adminId, [{ learningOutcome: 1, level: "NV" }]);
    const level = (lu: number) =>
      minor.sprints.getById(sprint.id, adminId).selfEvaluations.find((e) => e.learningOutcome === lu)?.level;

    minor.stories.update(story.id, adminId, { title: "Renamed", learningOutcomes: [1], status: "done" });
    expect(level(1)).toBe("NV");
    minor.stories.update(story.id, adminId, { learningOutcomes: [1, 4] });
    expect([level(1), level(4)]).toEqual(["NV", "V"]);
  });

  it("fills only empty argumentation when generating drafts", () => {
    const sprint = minor.sprints.create(adminId, { startDate: "2026-09-07" });
    minor.stories.create(adminId, sprint.id, { title: "Done", learningOutcomes: [1, 2], status: "done" });
    minor.stories.create(adminId, sprint.id, { title: "Open", learningOutcomes: [3] });
    minor.evaluations.saveSelfEvaluations(sprint.id, adminId, [
      { learningOutcome: 1, level: "NV", argumentation: "Written by hand" },
    ]);
    const drafts = minor.drafts.autoGenerate(sprint.id, adminId);
    expect(drafts[0]).toMatchObject({ level: "NV", argumentation: "Written by hand" });
    expect(drafts[1]).toMatchObject({ level: "V", argumentation: expect.stringContaining("Done") });
    expect(drafts[2]).toMatchObject({ level: "-", argumentation: expect.stringContaining("Open") });
    minor.stories.create(adminId, sprint.id, { title: "Later", learningOutcomes: [4], status: "done" });
    expect(minor.drafts.autoGenerate(sprint.id, adminId)[3].argumentation).toContain("Later");
  });

  it("refreshes text it wrote itself and keeps text with a change of the user", () => {
    const sprint = minor.sprints.create(adminId, { startDate: "2026-09-07" });
    const evidence = [{ type: "link" as const, title: "Demo", url: "https://example.com" }];
    const story = minor.stories.create(adminId, sprint.id, { title: "Login", learningOutcomes: [3, 4], evidence });
    const texts = () => minor.drafts.autoGenerate(sprint.id, adminId).map((e) => e.argumentation ?? "");
    expect(texts()[2]).toStartWith("In uitvoering:");
    const own = `${texts()[3]}\nIk leerde hoe tokens werken.`;
    minor.evaluations.saveSelfEvaluations(sprint.id, adminId, [{ learningOutcome: 4, level: "-", argumentation: own }]);

    minor.stories.update(story.id, adminId, { status: "done" });
    minor.stories.create(adminId, sprint.id, { title: "Later", learningOutcomes: [3] });
    const refreshed = texts();
    expect(refreshed[2]).toStartWith("Voltooide stories voor LU 3:");
    expect(refreshed[2]).toContain("In uitvoering:\n• ");
    expect(refreshed[3]).toBe(own);
  });
});
