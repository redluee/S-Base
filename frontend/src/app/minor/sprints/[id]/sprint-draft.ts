import type { MinorSelfEvaluation, MinorSprintFull, MinorTeacherAssessment } from "@/lib/api";
import { today } from "@backend/shared/dates";

export interface ReflectionDraft {
  date: string;
  whatLearned: string;
  whatRetained: string;
  whatChange: string;
}

/** What is on screen for a sprint: the last server version plus fields that may hold unsaved input. */
export interface SprintDraft {
  sprint: MinorSprintFull;
  selfEvals: MinorSelfEvaluation[];
  teacherAssessments: MinorTeacherAssessment[];
  reflection: ReflectionDraft;
}

function reflectionOf(sprint: MinorSprintFull): ReflectionDraft {
  return {
    date: sprint.reflection?.date || today(),
    whatLearned: sprint.reflection?.whatLearned || "",
    whatRetained: sprint.reflection?.whatRetained || "",
    whatChange: sprint.reflection?.whatChange || "",
  };
}

export function draftOf(sprint: MinorSprintFull): SprintDraft {
  return {
    sprint,
    selfEvals: sprint.selfEvaluations ?? [],
    teacherAssessments: sprint.teacherAssessments ?? [],
    reflection: reflectionOf(sprint),
  };
}

/** Takes the new server row, but keeps each field that the user changed since the previous server row. */
function mergeFields<T extends object>(local: T, previous: T | undefined, next: T, fields: (keyof T)[]): T {
  const merged = { ...next };
  for (const field of fields) {
    if (!previous || (local[field] ?? "") !== (previous[field] ?? "")) merged[field] = local[field];
  }
  return merged;
}

function mergeOutcomes<T extends { learningOutcome: number }>(
  local: T[],
  previous: T[],
  next: T[],
  fields: (keyof T)[],
): T[] {
  return next.map((row) => {
    const mine = local.find((item) => item.learningOutcome === row.learningOutcome);
    const before = previous.find((item) => item.learningOutcome === row.learningOutcome);
    return mine ? mergeFields(mine, before, row, fields) : row;
  });
}

/** Applies a fresh server version without throwing away unsaved input. */
export function mergeServerSprint(draft: SprintDraft, next: MinorSprintFull): SprintDraft {
  const previous = draftOf(draft.sprint);
  const server = draftOf(next);
  return {
    sprint: next,
    selfEvals: mergeOutcomes(draft.selfEvals, previous.selfEvals, server.selfEvals, ["level", "argumentation"]),
    teacherAssessments: mergeOutcomes(draft.teacherAssessments, previous.teacherAssessments, server.teacherAssessments, [
      "assessment",
      "notes",
    ]),
    reflection: mergeFields(draft.reflection, previous.reflection, server.reflection, [
      "date",
      "whatLearned",
      "whatRetained",
      "whatChange",
    ]),
  };
}
