import { describe, expect, it } from "bun:test";
import type { MinorSprintFull } from "@/lib/api";
import { findSprintByNumber } from "./lu";

const sprint = (id: number, sprintNumber: string, name: string) => ({ id, sprintNumber, name }) as MinorSprintFull;

describe("findSprintByNumber", () => {
  it("uses the first number of the sprint number, not every digit in it", () => {
    const sprints = [sprint(1, "1 (week 36)", "Start"), sprint(2, "Sprint 2.1", "Vervolg")];
    expect(findSprintByNumber(sprints, 1)?.id).toBe(1);
    expect(findSprintByNumber(sprints, 2)?.id).toBe(2);
    expect(findSprintByNumber(sprints, 21)).toBeUndefined();
  });

  it("looks at the name only when a sprint has no number", () => {
    const sprints = [sprint(1, "1", "Voorbereiding op sprint 2"), sprint(2, "2", "Bouwen"), sprint(3, "extra", "Sprint 3")];
    expect(findSprintByNumber(sprints, 2)?.id).toBe(2);
    expect(findSprintByNumber(sprints, 3)?.id).toBe(3);
    expect(findSprintByNumber(sprints.slice(0, 1), 2)).toBeUndefined();
  });
});
