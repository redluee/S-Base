import { describe, expect, it } from "bun:test";
import { parseTemplateJson, templateToJson } from "./template-json";

const template = {
  name: "Pull day",
  description: "Rustig opbouwen",
  targetMuscleGroups: "Rug",
  estimatedTime: 45,
  icon: "trophy" as const,
  exercises: [
    {
      exerciseName: "Assisted Pull-up",
      category: "Bodyweight" as const,
      defaultSets: 3,
      defaultReps: 8,
      defaultWeight: -25,
      defaultRpe: 8,
      defaultHeartRate: 140,
      defaultRestTime: 90,
      equipment: "machine",
      perSide: 0,
      isAssisted: 1,
    },
    { exerciseName: "Row", category: "Free Weights" as const, defaultSets: 3, defaultReps: 10, defaultWeight: 0 },
  ],
};

const parse = (data: unknown) => parseTemplateJson(JSON.stringify(data));
const parseExercise = (exercise: unknown) => parse({ name: "X", exercises: [exercise] }).template?.exercises[0];

describe("template export and import", () => {
  it("keeps everything on the way out and back in", () => {
    const imported = parse(templateToJson(template)).template;
    expect(imported).toMatchObject({
      name: "Pull day",
      description: "Rustig opbouwen",
      targetMuscleGroups: "Rug",
      estimatedTime: 45,
      icon: "trophy",
    });
    expect(imported?.exercises[0]).toEqual({
      exerciseName: "Assisted Pull-up",
      category: "Bodyweight" as const,
      sets: 3,
      reps: 8,
      weight: -25,
      distance: undefined,
      duration: undefined,
      defaultRestTime: 90,
      equipment: "machine",
      perSide: 0,
      isAssisted: 1,
      rpe: 8,
      heartRate: 140,
    });
    expect(imported?.exercises[1].weight).toBe(0);
  });

  it("infers assisted for legacy exports with negative weight and no flag", () => {
    expect(parseExercise({ exerciseName: "Dip", sets: 3, reps: 8, weight: -20 })).toMatchObject({
      isAssisted: 1,
      weight: -20,
    });
  });

  it("never yields a negative weight for non-assisted exercises", () => {
    expect(parseExercise({ exerciseName: "Curl", sets: 3, reps: 8, weight: -10, isAssisted: 0 })).toMatchObject({
      isAssisted: 0,
      weight: 10,
    });
  });

  it("reads numbers written as text and sets written out one by one", () => {
    expect(parseExercise({ name: "Squat", sets: "4", reps: "8-12", weight: "22,5", restTime: 60 })).toMatchObject({
      exerciseName: "Squat",
      sets: 4,
      reps: 8,
      weight: 22.5,
      defaultRestTime: 60,
    });
    expect(parseExercise({ name: "Squat", sets: [{ reps: 5, weight: 80 }, { reps: 5 }] })).toMatchObject({
      sets: 2,
      reps: 5,
      weight: 80,
    });
  });

  it("does not add reps to an exercise that goes by time or distance", () => {
    expect(parseExercise({ name: "Plank", sets: 3, duration: 60 })).toMatchObject({ reps: 0, duration: 60 });
    expect(parseExercise({ name: "Squat" })).toMatchObject({ sets: 1, reps: 10 });
  });

  it("explains in Dutch what is wrong with the file", () => {
    expect(parseTemplateJson("{ name:").error).toBe("Ongeldig JSON-formaat");
    expect(parse(null).error).toBe("Ongeldig JSON-formaat");
    expect(parse({ exercises: [{}] }).error).toBeDefined();
    expect(parse({ name: "X", exercises: [] }).error).toBeDefined();
    expect(parse({ name: "X", exercises: [{ name: "A" }, null] }).error).toContain("#2");
  });
});
