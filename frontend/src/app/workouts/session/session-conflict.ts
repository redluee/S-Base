import { ApiError } from "@/lib/api";
import { sessionElapsedSeconds } from "@/app/workouts/workout-time";

const LONG_SESSION_SECONDS = 4 * 3600;

export interface ActiveSessionInfo {
  sessionId: number;
  templateId: number | null;
  name: string | null;
  startedAt: string;
  pausedAt: string | null;
  pausedSeconds: number;
  exerciseCount: number;
  completedSetsCount: number;
}

export function parseSessionConflict(err: unknown): ActiveSessionInfo | null {
  if (!(err instanceof ApiError) || err.status !== 409 || err.key !== "workout.activeSessionExists") return null;
  const info = err.data?.activeSession as Partial<ActiveSessionInfo> | undefined;
  if (!info || typeof info.sessionId !== "number") return null;
  return {
    sessionId: info.sessionId,
    templateId: info.templateId ?? null,
    name: info.name ?? null,
    startedAt: info.startedAt ?? "",
    pausedAt: info.pausedAt ?? null,
    pausedSeconds: info.pausedSeconds ?? 0,
    exerciseCount: info.exerciseCount ?? 0,
    completedSetsCount: info.completedSetsCount ?? 0,
  };
}

// "review" is a workout that was left open: finishing it as is would log a duration of
// hours or days, so the user checks the duration first.
export type ConflictResolution = "complete" | "review" | "delete";

export function sessionPath(sessionId: number, finish = false): string {
  return `/workouts/session/${sessionId}${finish ? "?afronden=1" : ""}`;
}

interface LocalSessionSnapshot {
  exercises?: { sets?: { completed?: number | null }[] | null }[] | null;
}

export function hasLocalCompletedSets(local: LocalSessionSnapshot | null | undefined): boolean {
  return Boolean(local?.exercises?.some((ex) => ex.sets?.some((s) => s.completed === 1)));
}

export function conflictResolution(
  info: Pick<ActiveSessionInfo, "completedSetsCount" | "startedAt" | "pausedAt" | "pausedSeconds">,
  local?: LocalSessionSnapshot | null,
  nowMs: number = Date.now()
): ConflictResolution {
  if (info.completedSetsCount === 0 && !hasLocalCompletedSets(local)) return "delete";
  return info.startedAt && sessionElapsedSeconds(info, nowMs) > LONG_SESSION_SECONDS ? "review" : "complete";
}

export type ClosingResolution = Exclude<ConflictResolution, "review">;

export interface CloseSessionClient {
  complete: (id: number) => Promise<unknown>;
  delete: (id: number) => Promise<unknown>;
  syncLocal?: (id: number) => Promise<unknown>;
  clearLocal?: (id: number, resolution: ClosingResolution) => void;
}

function isNotFound(err: unknown): boolean {
  return err instanceof ApiError && err.status === 404;
}

export async function closeConflictingSession(
  info: ActiveSessionInfo,
  resolution: ClosingResolution,
  client: CloseSessionClient
): Promise<void> {
  try {
    if (resolution === "complete") {
      if (client.syncLocal) {
        try {
          await client.syncLocal(info.sessionId);
        } catch {
          // fall through: the server copy is completed as-is
        }
      }
      await client.complete(info.sessionId);
    } else {
      await client.delete(info.sessionId);
    }
  } catch (err) {
    if (!isNotFound(err)) throw err;
  }
  client.clearLocal?.(info.sessionId, resolution);
}
