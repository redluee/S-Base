import { and, asc, eq, isNotNull } from "drizzle-orm";
import db from "../../db/client";
import { workoutSessions } from "../../db/schema";
import { parseDateString, today } from "../../shared/dates";
import type { WorkoutSports } from "./workout-sports";

export class WorkoutActivity {
  constructor(private readonly sports: WorkoutSports) {}

  history(userId: number) {
    const workouts = db
      .select({
        sessionId: workoutSessions.sessionId,
        name: workoutSessions.name,
        completedAt: workoutSessions.completedAt,
      })
      .from(workoutSessions)
      .where(and(eq(workoutSessions.userId, userId), isNotNull(workoutSessions.completedAt)))
      .orderBy(asc(workoutSessions.completedAt))
      .all()
      .flatMap(({ sessionId, name, completedAt }) =>
        completedAt ? [{ sessionId, name, date: today(parseDateString(completedAt)) }] : [],
      );
    return {
      sports: this.sports.all(userId),
      sportDays: this.sports.since(userId, ""),
      workouts,
    };
  }
}
