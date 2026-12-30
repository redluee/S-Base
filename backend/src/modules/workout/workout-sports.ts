import { and, asc, desc, eq, gte, sql } from "drizzle-orm";
import db from "../../db/client";
import { sportActivities, sports } from "../../db/schema";
import { daysBetween, isCalendarDate, today } from "../../shared/dates";
import { SPORT_BACKDATE_DAYS, type SportIconKey } from "../../shared/workout";
import { ConflictError, NotFoundError, ValidationError } from "../../utils/errors";

export interface SportInput {
  name: string;
  icon: SportIconKey;
}

const fields = { sportId: sports.sportId, name: sports.name, icon: sports.icon, hidden: sports.hidden };

export class WorkoutSports {
  list(userId: number) {
    return this.all(userId).filter((sport) => !sport.hidden);
  }

  all(userId: number) {
    return db.select(fields).from(sports).where(eq(sports.userId, userId)).orderBy(asc(sports.sportId)).all();
  }

  create(userId: number, input: SportInput) {
    const name = this.cleanName(input.name);
    const existing = this.findByName(userId, name);
    if (existing && !existing.hidden) throw new ConflictError("workout.sportExists");
    if (existing) {
      return db
        .update(sports)
        .set({ name, icon: input.icon, hidden: false })
        .where(eq(sports.sportId, existing.sportId))
        .returning(fields)
        .get();
    }
    return db.insert(sports).values({ userId, name, icon: input.icon }).returning(fields).get();
  }

  update(userId: number, sportId: number, input: SportInput) {
    this.owned(userId, sportId);
    const name = this.cleanName(input.name);
    const existing = this.findByName(userId, name);
    if (existing && existing.sportId !== sportId) throw new ConflictError("workout.sportExists");
    return db.update(sports).set({ name, icon: input.icon }).where(eq(sports.sportId, sportId)).returning(fields).get();
  }

  remove(userId: number, sportId: number) {
    this.owned(userId, sportId);
    const used = db
      .select({ activityId: sportActivities.activityId })
      .from(sportActivities)
      .where(eq(sportActivities.sportId, sportId))
      .get();
    if (used) db.update(sports).set({ hidden: true }).where(eq(sports.sportId, sportId)).run();
    else db.delete(sports).where(eq(sports.sportId, sportId)).run();
    return { sportId };
  }

  log(userId: number, date: string, sportId: number) {
    if (!isCalendarDate(date)) throw new ValidationError("workout.invalidDate");
    const age = daysBetween(date, today());
    if (age < 0 || age > SPORT_BACKDATE_DAYS) throw new ValidationError("workout.sportDateRange");
    this.owned(userId, sportId);
    db.insert(sportActivities).values({ userId, date, sportId }).onConflictDoNothing().run();
    return { date, sportId };
  }

  unlog(userId: number, date: string, sportId: number) {
    db.delete(sportActivities)
      .where(
        and(eq(sportActivities.userId, userId), eq(sportActivities.date, date), eq(sportActivities.sportId, sportId)),
      )
      .run();
    return { date, sportId };
  }

  since(userId: number, date: string) {
    return db
      .select({ date: sportActivities.date, sportId: sportActivities.sportId })
      .from(sportActivities)
      .where(and(eq(sportActivities.userId, userId), gte(sportActivities.date, date)))
      .orderBy(asc(sportActivities.date), asc(sportActivities.activityId))
      .all();
  }

  lastSportId(userId: number): number | null {
    const latest = db
      .select({ sportId: sportActivities.sportId })
      .from(sportActivities)
      .innerJoin(sports, eq(sports.sportId, sportActivities.sportId))
      .where(and(eq(sportActivities.userId, userId), eq(sports.hidden, false)))
      .orderBy(desc(sportActivities.date), desc(sportActivities.activityId))
      .get();
    return latest?.sportId ?? null;
  }

  private owned(userId: number, sportId: number) {
    const sport = db
      .select(fields)
      .from(sports)
      .where(and(eq(sports.sportId, sportId), eq(sports.userId, userId)))
      .get();
    if (!sport) throw new NotFoundError("workout.sportNotFound");
    return sport;
  }

  private findByName(userId: number, name: string) {
    return db
      .select(fields)
      .from(sports)
      .where(and(eq(sports.userId, userId), sql`LOWER(${sports.name}) = LOWER(${name})`))
      .get();
  }

  private cleanName(value: string) {
    const name = value.trim();
    if (!name) throw new ValidationError("workout.sportNameRequired");
    return name;
  }
}
