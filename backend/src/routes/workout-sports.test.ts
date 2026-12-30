import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { setUserModules } from "../auth/modules";
import { workout } from "../context";
import db from "../db/client";
import { sports, users, workoutSessions } from "../db/schema";
import { addDays } from "../modules/dashboard/dashboard-dates";
import { today } from "../shared/dates";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";

const USERNAME = "admin";

describe("workout sports", () => {
  let userId: number;
  let otherId: number;
  let cookie: string;

  const idOf = (username: string) => db.select().from(users).where(eq(users.username, username)).get()!.userId;

  const addSport = async (name: string, icon = "padel") => {
    const response = await call(cookie, "POST", "/api/workouts/sports", { name, icon });
    return { status: response.status, body: (await response.json()) as { sportId: number; name: string } };
  };

  beforeEach(async () => {
    await setupTestDb();
    userId = idOf(USERNAME);
    otherId = idOf("tester");
    db.delete(sports).run();
    db.delete(workoutSessions).run();
    setUserModules(userId, ["workout"]);
    cookie = await login(USERNAME);
  });

  it("starts empty and keeps the sports a user adds", async () => {
    expect(workout.sports.list(userId)).toEqual([]);
    expect((await addSport("  Padel ")).body.name).toBe("Padel");
    expect(workout.sports.list(userId).map((sport) => sport.name)).toEqual(["Padel"]);
    expect(workout.sports.list(otherId)).toEqual([]);
  });

  it("rejects empty and duplicate names and unknown icons", async () => {
    await addSport("Padel");
    expect((await addSport("padel")).status).toBe(409);
    expect((await addSport("   ")).status).toBe(400);
    expect((await addSport("Curling", "curling")).status).toBe(400);
  });

  it("renames a sport and changes its icon", async () => {
    const { sportId } = (await addSport("Padel")).body;
    const path = `/api/workouts/sports/${sportId}`;
    expect((await call(cookie, "PUT", path, { name: "Tennis", icon: "tennis" })).status).toBe(200);
    expect(workout.sports.list(userId)).toEqual([{ sportId, name: "Tennis", icon: "tennis", hidden: false }]);
  });

  it("logs a day once and removes it", async () => {
    const { sportId } = (await addSport("Padel")).body;
    const day = addDays(today(), -1);
    const path = `/api/workouts/sport-days/${day}/${sportId}`;
    expect((await call(cookie, "PUT", path)).status).toBe(200);
    expect((await call(cookie, "PUT", path)).status).toBe(200);
    expect(workout.sports.since(userId, day)).toEqual([{ date: day, sportId }]);
    expect((await call(cookie, "DELETE", path)).status).toBe(200);
    expect(workout.sports.since(userId, day)).toEqual([]);
  });

  it("never touches another user's sport", async () => {
    const foreign = workout.sports.create(otherId, { name: "Padel", icon: "padel" }).sportId;
    const path = `/api/workouts/sports/${foreign}`;
    expect((await call(cookie, "PUT", path, { name: "Mine", icon: "padel" })).status).toBe(404);
    expect((await call(cookie, "DELETE", path)).status).toBe(404);
    expect((await call(cookie, "PUT", `/api/workouts/sport-days/${today()}/${foreign}`)).status).toBe(404);
  });

  it("rejects impossible dates and days outside the range", async () => {
    const { sportId } = (await addSport("Padel")).body;
    for (const day of ["2026-02-30", addDays(today(), 1), addDays(today(), -400)]) {
      expect((await call(cookie, "PUT", `/api/workouts/sport-days/${day}/${sportId}`)).status).toBe(400);
    }
    expect((await call("", "PUT", `/api/workouts/sport-days/${today()}/${sportId}`)).status).toBe(401);
  });

  it("hides a removed sport that has history and brings it back when added again", async () => {
    const used = (await addSport("Padel")).body.sportId;
    const unused = (await addSport("Tennis", "tennis")).body.sportId;
    workout.sports.log(userId, today(), used);
    workout.sports.remove(userId, used);
    workout.sports.remove(userId, unused);
    expect(workout.sports.list(userId)).toEqual([]);
    expect(workout.sports.all(userId).map((sport) => sport.sportId)).toEqual([used]);
    expect(workout.sports.lastSportId(userId)).toBeNull();
    expect((await addSport("padel")).body.sportId).toBe(used);
  });

  it("returns the whole history", async () => {
    const { sportId } = (await addSport("Padel")).body;
    workout.sports.log(userId, today(), sportId);
    const session = workout.sessions.create(userId);
    workout.sessions.complete(session.sessionId, userId);
    const response = await call(cookie, "GET", "/api/workouts/activity");
    const history = (await response.json()) as { sportDays: unknown[]; workouts: { date: string }[] };
    expect(history.sportDays).toEqual([{ date: today(), sportId }]);
    expect(history.workouts.map((entry) => entry.date)).toEqual([today()]);
  });
});
