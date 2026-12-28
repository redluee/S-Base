import { effectiveVolume } from "@backend/shared/workout";
import { parseDateString } from "@backend/shared/dates";
import { formatNumberNl } from "@/app/workouts/number-input";
import { formatMinutesSeconds } from "@/app/workouts/duration";
import type { ExerciseProgressSession, ExerciseProgressSet } from "@backend/types/workout";

export type ProgressRange = "1M" | "1Y" | "all";
export type StatMode = "weight" | "reps" | "time";
export type ProgressMetric = "volume" | StatMode;

const DAY = 24 * 60 * 60 * 1000;

export function filterByRange<T extends { startedAt: string }>(sessions: T[], range: ProgressRange, now: Date): T[] {
  if (range === "all") return sessions;
  const days = range === "1M" ? 31 : 366;
  const cutoff = now.getTime() - days * DAY;
  return sessions.filter((s) => parseDateString(s.startedAt).getTime() >= cutoff);
}

export function statModeFor(sets: ExerciseProgressSet[]): StatMode {
  if (sets.some((s) => s.weight != null && s.weight !== 0)) return "weight";
  if (sets.some((s) => (s.reps ?? 0) > 0)) return "reps";
  return "time";
}

export function doneSets(session: ExerciseProgressSession) {
  const completed = session.sets.filter((s) => s.completed === 1);
  return completed.length > 0 ? completed : session.sets;
}

export function topValue(session: ExerciseProgressSession, mode: StatMode): number {
  const sets = doneSets(session);
  if (mode === "weight") return Math.max(0, ...sets.map((s) => s.weight ?? 0));
  if (mode === "reps") return Math.max(0, ...sets.map((s) => s.reps ?? 0));
  return Math.max(0, ...sets.map((s) => s.duration ?? 0));
}

export function formatSet(set: ExerciseProgressSet, repsUnit: string): string {
  const weight = set.weight ? `${formatNumberNl(set.weight)} kg` : null;
  if (set.distance) {
    const distance = `${formatNumberNl(set.distance)} km`;
    return set.duration ? `${distance} in ${formatMinutesSeconds(set.duration)}` : distance;
  }
  if (set.reps) return weight ? `${weight} × ${set.reps}` : `${set.reps} ${repsUnit}`;
  if (set.duration) {
    const duration = formatMinutesSeconds(set.duration);
    return weight ? `${duration} + ${weight}` : duration;
  }
  return weight ?? "—";
}

export function bestSet(sessions: ExerciseProgressSession[], mode: StatMode) {
  const score = (s: ExerciseProgressSet) =>
    mode === "weight" ? [s.weight ?? 0, s.reps ?? 0] : mode === "reps" ? [s.reps ?? 0, 0] : [s.duration ?? 0, 0];
  let best: { set: ExerciseProgressSet; startedAt: string } | null = null;
  for (const session of sessions) {
    for (const set of doneSets(session)) {
      const [main, tie] = score(set);
      if (main <= 0) continue;
      const [bestMain, bestTie] = best ? score(best.set) : [0, 0];
      if (main > bestMain || (main === bestMain && tie > bestTie)) best = { set, startedAt: session.startedAt };
    }
  }
  return best;
}

export function sessionVolume(session: ExerciseProgressSession): number {
  return doneSets(session).reduce((sum, s) => sum + effectiveVolume(s.weight, s.reps), 0);
}

export function metricValue(session: ExerciseProgressSession, metric: ProgressMetric): number {
  if (metric === "volume") return sessionVolume(session);
  if (metric === "reps") return doneSets(session).reduce((sum, s) => sum + (s.reps ?? 0), 0);
  return topValue(session, metric);
}

export function availableMetrics(sessions: ExerciseProgressSession[]): ProgressMetric[] {
  const metrics = (["volume", "weight", "reps"] as const).filter((metric) =>
    sessions.some((s) => metricValue(s, metric) > 0),
  );
  return metrics.length > 0 ? metrics : ["time"];
}

export function progressSummary(sessions: ExerciseProgressSession[], metric: ProgressMetric) {
  const values = sessions.map((s) => metricValue(s, metric));
  const latest = values.at(-1) ?? 0;
  const delta = values.length > 1 ? latest - values[0] : 0;

  let peak: { value: number; startedAt: string } | null = null;
  for (const session of sessions) {
    const volume = sessionVolume(session);
    if (volume > 0 && (!peak || volume > peak.value)) peak = { value: volume, startedAt: session.startedAt };
  }

  const completed = sessions.flatMap((s) => s.sets.filter((set) => set.completed === 1));
  const completedReps = completed.reduce((sum, s) => sum + (s.reps ?? 0), 0);
  const totalDuration = completed.reduce((sum, s) => sum + (s.duration ?? 0), 0);
  const weighted = completed.filter((s) => s.weight != null && s.weight !== 0);
  const workingWeight =
    weighted.length > 0 ? weighted.reduce((sum, s) => sum + (s.weight ?? 0), 0) / weighted.length : null;
  const avgReps = weighted.length > 0 ? weighted.reduce((sum, s) => sum + (s.reps ?? 0), 0) / weighted.length : null;

  return { values, latest, delta, peak, completedReps, totalDuration, workingWeight, avgReps };
}

export function timePositions(startedAts: string[]): number[] {
  const times = startedAts.map((iso) => parseDateString(iso).getTime());
  if (times.length === 1) return [0.5];
  const first = times[0];
  const span = times[times.length - 1] - first;
  return times.map((time, i) => (span > 0 ? (time - first) / span : i / (times.length - 1)));
}

export function nearestIndex(positions: number[], target: number): number {
  return positions.reduce(
    (best, position, i) => (Math.abs(position - target) <= Math.abs(positions[best] - target) ? i : best),
    0
  );
}

export function linePath(points: Array<{ x: number; y: number }>, radius = 4): string {
  if (points.length === 0) return "";
  let d = `M${points[0].x},${points[0].y}`;
  for (let i = 1; i < points.length - 1; i++) {
    const corner = points[i];
    const start = towards(corner, points[i - 1], radius);
    const end = towards(corner, points[i + 1], radius);
    d += ` L${start.x},${start.y} Q${corner.x},${corner.y} ${end.x},${end.y}`;
  }
  const last = points[points.length - 1];
  return points.length > 1 ? `${d} L${last.x},${last.y}` : d;
}

function towards(from: { x: number; y: number }, to: { x: number; y: number }, distance: number) {
  const length = Math.hypot(to.x - from.x, to.y - from.y);
  const f = length > 0 ? Math.min(distance / length, 0.5) : 0;
  return { x: round(from.x + (to.x - from.x) * f), y: round(from.y + (to.y - from.y) * f) };
}

function round(n: number) {
  return Math.round(n * 100) / 100;
}
