import { describe, expect, it } from "bun:test";
import type { MinorSprintFull } from "@/lib/api";
import { draftOf, mergeServerSprint } from "./sprint-draft";

function sprint(changes: Partial<MinorSprintFull> = {}): MinorSprintFull {
  return {
    id: 1,
    name: "Sprint 1",
    stories: [],
    feedback: [],
    selfEvaluations: [
      { learningOutcome: 1, level: "-", argumentation: "" },
      { learningOutcome: 2, level: "-", argumentation: "" },
    ],
    teacherAssessments: [{ learningOutcome: 1, assessment: "-", notes: null }],
    reflection: { date: "2026-09-20", whatLearned: "", whatRetained: "", whatChange: "" },
    ...changes,
  } as unknown as MinorSprintFull;
}

describe("mergeServerSprint", () => {
  it("keeps unsaved text while taking over everything else", () => {
    const draft = draftOf(sprint());
    draft.selfEvals = draft.selfEvals.map((e) => (e.learningOutcome === 1 ? { ...e, argumentation: "Typing" } : e));
    draft.reflection = { ...draft.reflection, whatLearned: "Not saved yet" };
    draft.teacherAssessments = [{ ...draft.teacherAssessments[0], notes: "Well done" }];

    const merged = mergeServerSprint(
      draft,
      sprint({
        name: "Renamed",
        selfEvaluations: [
          { learningOutcome: 1, level: "V", argumentation: "" },
          { learningOutcome: 2, level: "V", argumentation: "Server" },
        ] as MinorSprintFull["selfEvaluations"],
        reflection: { date: "2026-09-21", whatLearned: "", whatRetained: "Server", whatChange: "" } as MinorSprintFull["reflection"],
      }),
    );
    expect(merged.sprint.name).toBe("Renamed");
    expect(merged.selfEvals.map((e) => [e.level, e.argumentation])).toEqual([
      ["V", "Typing"],
      ["V", "Server"],
    ]);
    expect(merged.teacherAssessments[0].notes).toBe("Well done");
    expect(merged.reflection).toEqual({
      date: "2026-09-21",
      whatLearned: "Not saved yet",
      whatRetained: "Server",
      whatChange: "",
    });
  });

  it("replaces an untouched stale version completely", () => {
    const fresh = sprint({ reflection: { date: "2026-09-22", whatLearned: "Saved elsewhere" } as MinorSprintFull["reflection"] });
    expect(mergeServerSprint(draftOf(sprint()), fresh)).toEqual(draftOf(fresh));
  });
});
