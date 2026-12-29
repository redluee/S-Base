import { t } from "@/lib/lang";
import type { FullWorkoutTemplate } from "@backend/types/workout";
import { DEFAULT_CATEGORY, DEFAULT_REPS, isWorkoutIcon, type WorkoutIcon } from "@backend/shared/workout";

type StoredExercise = FullWorkoutTemplate["exercises"][number];
type ExportableTemplate = Pick<FullWorkoutTemplate, "name"> &
  Partial<Pick<FullWorkoutTemplate, "description" | "targetMuscleGroups" | "estimatedTime" | "icon">> & {
    exercises: (Pick<StoredExercise, "exerciseName"> & Partial<StoredExercise>)[];
  };

export interface TemplateJsonExercise {
  exerciseName: string;
  category?: string;
  sets?: number;
  reps?: number;
  weight?: number;
  distance?: number;
  duration?: number;
  defaultRestTime?: number;
  equipment?: string;
  perSide?: number;
  isAssisted?: number;
  rpe?: number;
  heartRate?: number;
}

export interface TemplateJson {
  name: string;
  description?: string;
  targetMuscleGroups?: string;
  estimatedTime?: number;
  icon?: WorkoutIcon;
  exercises: TemplateJsonExercise[];
}

const positive = (value: number | null | undefined) => (value && value > 0 ? value : undefined);

export function templateToJson(template: ExportableTemplate): TemplateJson {
  return {
    name: template.name,
    description: template.description || undefined,
    targetMuscleGroups: template.targetMuscleGroups || undefined,
    estimatedTime: template.estimatedTime || undefined,
    icon: isWorkoutIcon(template.icon) ? template.icon : undefined,
    exercises: template.exercises.map((ex) => ({
      exerciseName: ex.exerciseName,
      category: ex.category || undefined,
      sets: ex.defaultSets ?? undefined,
      reps: ex.defaultReps ?? undefined,
      weight: ex.defaultWeight ?? undefined,
      distance: positive(ex.defaultDistance),
      duration: positive(ex.defaultDuration),
      defaultRestTime: positive(ex.defaultRestTime),
      equipment: ex.equipment || undefined,
      perSide: ex.perSide ? 1 : undefined,
      isAssisted: ex.isAssisted ? 1 : undefined,
      rpe: ex.defaultRpe ?? undefined,
      heartRate: ex.defaultHeartRate ?? undefined,
    })),
  };
}

type JsonObject = Record<string, unknown>;

function isObject(value: unknown): value is JsonObject {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function textOf(...values: unknown[]): string | undefined {
  const value = values.find((candidate) => typeof candidate === "string" || typeof candidate === "number");
  return value === undefined ? undefined : String(value).trim() || undefined;
}

/** Files made elsewhere also hold "8", "22,5" or "8-12": the first number counts. */
function numberOf(...values: unknown[]): number | undefined {
  for (const value of values) {
    const number = typeof value === "string" ? parseFloat(value.replace(",", ".")) : value;
    if (typeof number === "number" && Number.isFinite(number)) return number;
  }
  return undefined;
}

function exerciseFromJson(ex: JsonObject, exerciseName: string): TemplateJsonExercise {
  const listedSets = Array.isArray(ex.sets) ? ex.sets : null;
  const firstSet: JsonObject = isObject(listedSets?.[0]) ? listedSets[0] : {};
  const distance = numberOf(ex.defaultDistance, ex.distance, firstSet.distance);
  const duration = numberOf(ex.defaultDuration, ex.duration, firstSet.duration);
  const reps = numberOf(ex.defaultReps, ex.reps, firstSet.reps) ?? (distance || duration ? 0 : DEFAULT_REPS);
  const sets = numberOf(ex.defaultSets, listedSets ? listedSets.length : ex.sets) ?? 1;
  const weight = numberOf(ex.defaultWeight, ex.weight, firstSet.weight);
  const isAssisted = ex.isAssisted != null ? Boolean(Number(ex.isAssisted)) : weight !== undefined && weight < 0;

  return {
    exerciseName,
    category: textOf(ex.category) ?? DEFAULT_CATEGORY,
    sets: Math.max(1, Math.round(sets)),
    reps: Math.max(0, Math.round(reps)),
    weight: weight && (isAssisted ? -Math.abs(weight) : Math.abs(weight)),
    distance,
    duration,
    defaultRestTime: numberOf(ex.defaultRestTime, ex.restTime),
    equipment: textOf(ex.equipment),
    perSide: ex.perSide ? 1 : 0,
    isAssisted: isAssisted ? 1 : 0,
    rpe: numberOf(ex.defaultRpe, ex.rpe),
    heartRate: numberOf(ex.defaultHeartRate, ex.heartRate),
  };
}

export type ParsedTemplate = { template: TemplateJson; error?: undefined } | { template?: undefined; error: string };

export function parseTemplateJson(json: string): ParsedTemplate {
  let data: unknown;
  try {
    data = JSON.parse(json);
  } catch {
    return { error: t("Invalid JSON format") };
  }
  if (!isObject(data)) return { error: t("Invalid JSON format") };

  const name = textOf(data.name, data.title);
  if (!name) return { error: t("Template name is required in JSON") };
  if (!Array.isArray(data.exercises) || data.exercises.length === 0) {
    return { error: t("At least one exercise is required in JSON") };
  }

  const exercises: TemplateJsonExercise[] = [];
  for (const [index, ex] of data.exercises.entries()) {
    const exerciseName = isObject(ex) ? textOf(ex.exerciseName, ex.name) : undefined;
    if (!isObject(ex) || !exerciseName) {
      return { error: `${t("Exercise")} #${index + 1}: ${t("Exercise name is required.")}` };
    }
    exercises.push(exerciseFromJson(ex, exerciseName));
  }

  return {
    template: {
      name,
      description: textOf(data.description, data.notes),
      targetMuscleGroups: textOf(data.targetMuscleGroups),
      estimatedTime: numberOf(data.estimatedTime),
      icon: isWorkoutIcon(data.icon) ? data.icon : undefined,
      exercises,
    },
  };
}
