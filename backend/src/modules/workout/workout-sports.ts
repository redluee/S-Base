import { and, asc, desc, eq, gte } from "drizzle-orm";
import db from "../../db/client";
import { sportActivities } from "../../db/schema";
import { daysBetween, isCalendarDate, today } from "../../shared/dates";
import { SPORT_BACKDATE_DAYS, type Sport } from "../../shared/workout";
import { ValidationError } from "../../utils/errors";

export class WorkoutSports {
  log(userId: number, date: string, sport: Sport) {
    if (!isCalendarDate(date)) throw new ValidationError("workout.invalidDate");
    const age = daysBetween(date, today());
    if (age < 0 || age > SPORT_BACKDATE_DAYS) throw new ValidationError("workout.sportDateRange");
    db.insert(sportActivities).values({ userId, date, sport }).onConflictDoNothing().run();
    return { date, sport };
  }

  remove(userId: number, date: string, sport: Sport) {
    db.delete(sportActivities)
      .where(and(eq(sportActivities.userId, userId), eq(sportActivities.date, date), eq(sportActivities.sport, sport)))
      .run();
    return { date, sport };
  }

  since(userId: number, date: string) {
    return db
      .select({ date: sportActivities.date, sport: sportActivities.sport })
      .from(sportActivities)
      .where(and(eq(sportActivities.userId, userId), gte(sportActivities.date, date)))
      .orderBy(asc(sportActivities.date), asc(sportActivities.activityId))
      .all();
  }

  lastSport(userId: number): Sport | null {
    const latest = db
      .select({ sport: sportActivities.sport })
      .from(sportActivities)
      .where(eq(sportActivities.userId, userId))
      .orderBy(desc(sportActivities.date), desc(sportActivities.activityId))
      .get();
    return latest?.sport ?? null;
  }
}
