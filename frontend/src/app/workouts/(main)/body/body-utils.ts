import type { Measurement, MeasurementPhoto } from "@/lib/api";
import { t } from "@/lib/lang";
import { APP_TIME_ZONE } from "@backend/shared/dates";
import { CIRCUMFERENCE_FIELDS, type CircumferenceField } from "@backend/shared/workout";

export type { Measurement };
export type Photo = MeasurementPhoto;

export type ChartTab = "weight" | "fat" | "muscle" | "bmi";

const CIRCUMFERENCE_LABEL_KEYS: Record<CircumferenceField, string> = {
  waist: "Middel",
  chest: "Borst",
  hips: "Heupen",
  biceps: "Biceps",
  thighs: "Bovenbenen",
  shoulders: "Schouders",
  neck: "Nek",
  calves: "Kuiten",
};

export function circumferenceLabels(): { key: CircumferenceField; label: string }[] {
  return CIRCUMFERENCE_FIELDS.map((key) => ({ key, label: t(CIRCUMFERENCE_LABEL_KEYS[key]) }));
}

export interface FormValues {
  height: string;
  weight: string;
  bodyFat: string;
  skeletalMuscle: string;
  fatMass: string;
  waist: string;
  chest: string;
  hips: string;
  biceps: string;
  thighs: string;
  shoulders: string;
  neck: string;
  calves: string;
}

export const EMPTY_FORM: FormValues = {
  height: "",
  weight: "",
  bodyFat: "",
  skeletalMuscle: "",
  fatMass: "",
  waist: "",
  chest: "",
  hips: "",
  biceps: "",
  thighs: "",
  shoulders: "",
  neck: "",
  calves: "",
};

export function parseNumberInput(v: string): number | null {
  if (!v) return null;
  const num = parseFloat(v.replace(",", "."));
  return isNaN(num) ? null : num;
}

export function formFromLog(log: Measurement): FormValues {
  return {
    height: log.height?.toString() ?? "",
    weight: log.weight?.toString() ?? "",
    bodyFat: log.bodyFat?.toString() ?? "",
    skeletalMuscle: log.skeletalMuscle?.toString() ?? "",
    fatMass: log.fatMass?.toString() ?? "",
    waist: log.waist?.toString() ?? "",
    chest: log.chest?.toString() ?? "",
    hips: log.hips?.toString() ?? "",
    biceps: log.biceps?.toString() ?? "",
    thighs: log.thighs?.toString() ?? "",
    shoulders: log.shoulders?.toString() ?? "",
    neck: log.neck?.toString() ?? "",
    calves: log.calves?.toString() ?? "",
  };
}

export function formToPayload(form: FormValues) {
  return {
    height: parseNumberInput(form.height),
    weight: parseNumberInput(form.weight),
    bodyFat: parseNumberInput(form.bodyFat),
    skeletalMuscle: parseNumberInput(form.skeletalMuscle),
    fatMass: parseNumberInput(form.fatMass),
    waist: parseNumberInput(form.waist),
    chest: parseNumberInput(form.chest),
    hips: parseNumberInput(form.hips),
    biceps: parseNumberInput(form.biceps),
    thighs: parseNumberInput(form.thighs),
    shoulders: parseNumberInput(form.shoulders),
    neck: parseNumberInput(form.neck),
    calves: parseNumberInput(form.calves),
  };
}

export function hasCircumferences(log: Measurement): boolean {
  return CIRCUMFERENCE_FIELDS.some((key) => Boolean(log[key]));
}

export function getAutofilledHeight(date: string, currentLogs: Measurement[]): string {
  const sortedPast = [...currentLogs]
    .filter((l) => l.date <= date && l.height !== null)
    .sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime());
  return sortedPast.length > 0 && sortedPast[0].height ? sortedPast[0].height.toString() : "";
}

export function calculateBMI(weight: number | null, height: number | null): number | null {
  if (!weight || !height) return null;
  const heightInMeters = height / 100;
  return parseFloat((weight / (heightInMeters * heightInMeters)).toFixed(1));
}

export function formatMeasurementDate(date: string, withYear = true): string {
  return new Date(`${date}T12:00:00Z`).toLocaleDateString("nl-NL", {
    timeZone: APP_TIME_ZONE,
    day: "numeric",
    month: "short",
    ...(withYear ? { year: "numeric" } : {}),
  });
}

export function preventInvalidInput(e: React.KeyboardEvent<HTMLInputElement>) {
  if (["e", "E", "+", "-"].includes(e.key)) {
    e.preventDefault();
  }
}
