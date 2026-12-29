import { beforeEach, describe, expect, it } from "bun:test";
import { eq, inArray } from "drizzle-orm";
import { hashPassword } from "../auth";
import { type ModuleName, setUserModules } from "../auth/modules";
import { dashboard, workout } from "../context";
import db from "../db/client";
import { listItems, lists, movieEntries, todoTasks, users, workoutSessions, workoutTemplates } from "../db/schema";
import { DASHBOARD_TASK_LIMIT, sortByUrgency } from "../modules/dashboard/dashboard-planning";
import { addDays, lastMonths, startOfWeek } from "../modules/dashboard/dashboard-dates";
import { today } from "../shared/dates";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
import { type DashboardLayout, EMPTY_DASHBOARD_LAYOUT } from "../shared/dashboard";
import type { DashboardGlances } from "../types/dashboard";

const USERNAME = "dashboard-user";
const NOW = new Date("2026-03-18T10:00:00Z");
let userId: number;

async function glances(modules: ModuleName[]): Promise<DashboardGlances> {
  setUserModules(userId, modules);
  const res = await call(await login(USERNAME), "GET", "/api/dashboard");
  expect(res.status).toBe(200);
  return (await res.json()) as DashboardGlances;
}

function addTask(title: string, dueDate: string | null, position: number, flagged = false) {
  const at = NOW.toISOString();
  db.insert(todoTasks).values({ userId, title, dueDate, flagged, position, createdAt: at, lastEditedAt: at }).run();
}

describe("dashboard", () => {
  beforeEach(async () => {
    await setupTestDb();
    const previous = db.select().from(users).where(eq(users.username, USERNAME)).get();
    if (previous) db.delete(workoutTemplates).where(eq(workoutTemplates.userId, previous.userId)).run();
    db.delete(users)
      .where(inArray(users.username, [USERNAME]))
      .run();
    userId = db
      .insert(users)
      .values({ username: USERNAME, pswdHash: await hashPassword(USERNAME) })
      .returning()
      .get().userId;
  });

  it("requires a login", async () => {
    expect((await call("", "GET", "/api/dashboard")).status).toBe(401);
  });

  it("serves the live system figures to pulse users only", async () => {
    setUserModules(userId, []);
    expect((await call(await login(USERNAME), "GET", "/api/pulse/glance")).status).toBe(403);

    setUserModules(userId, ["pulse"]);
    const res = await call(await login(USERNAME), "GET", "/api/pulse/glance");
    expect(res.status).toBe(200);
    expect(Object.keys((await res.json()) as object).sort()).toEqual([
      "loadPercent",
      "memoryPercent",
      "pausedUsers",
      "totalUsers",
      "uptimeSeconds",
    ]);
  });

  it("returns only the modules the user may open", async () => {
    expect(await glances([])).toEqual({});
    expect(Object.keys(await glances(["todo", "finance"])).sort()).toEqual(["finance", "todo"]);
    expect(Object.keys(await glances(["you", "lyric_quotes"]))).toEqual([]);
    expect(Object.keys(await glances(["minecraft:monitor"]))).toEqual(["minecraft"]);
  });

  it("answers every module for a user without any data", async () => {
    const result = await glances([
      "todo",
      "workout",
      "finance",
      "cashflow",
      "lists",
      "movies",
      "recipes",
      "minecraft",
      "minor",
      "resume",
      "pulse",
    ]);
    expect(Object.keys(result)).toHaveLength(11);
    expect(result.finance).toEqual({ totalCents: null, changeCents: null, history: [] });
    expect(result.workout).toMatchObject({ active: null, templates: [] });
    expect(result.minor).toEqual({ sprint: null, progress: 0, daysUntilShowAndGrow: null });
    expect(result.resume).toEqual({ count: 0, latest: null });
  });

  it("puts due tasks first, then flagged ones, and caps the list", () => {
    addTask("Later", "2026-04-01", 0);
    addTask("Flagged", null, 1, true);
    addTask("Today", "2026-03-18", 2);
    addTask("Overdue", "2026-03-10", 3);
    for (let i = 0; i < DASHBOARD_TASK_LIMIT; i++) addTask(`Plain ${i}`, null, 4 + i);
    const todo = dashboard.planning.todo(userId, NOW);
    expect(todo).toMatchObject({ open: 4 + DASHBOARD_TASK_LIMIT, overdue: 1, today: 1 });
    expect(todo.tasks).toHaveLength(DASHBOARD_TASK_LIMIT);
    expect(todo.tasks.slice(0, 4).map((task) => task.title)).toEqual(["Overdue", "Today", "Flagged", "Later"]);
    expect(sortByUrgency([], "2026-03-18")).toEqual([]);
  });

  it("counts workouts per weekday", () => {
    for (const day of ["2026-03-16", "2026-03-16", "2026-03-17", "2026-03-09", "2025-01-01"]) {
      const at = `${day} 12:00:00`;
      db.insert(workoutSessions).values({ userId, startedAt: at, completedAt: at }).run();
    }
    const workout = dashboard.planning.workout(userId, NOW);
    expect(workout.week.map((entry) => entry.count)).toEqual([2, 1, 0, 0, 0, 0, 0]);
    expect(workout.week[0].date).toBe("2026-03-16");
  });

  it("returns logged sports and the last one used", () => {
    workout.sports.log(userId, "2026-03-09", "padel");
    workout.sports.log(userId, "2026-03-13", "running");
    workout.sports.log(userId, "2026-03-17", "volleyball");
    const result = dashboard.planning.workout(userId, NOW);
    expect(result.sports).toEqual([
      { date: "2026-03-13", sport: "running" },
      { date: "2026-03-17", sport: "volleyball" },
    ]);
    expect(result.lastSport).toBe("volleyball");
    expect(result.week.every((day) => day.count === 0)).toBe(true);
  });

  it("logs a sport once, removes it, and keeps it per user", async () => {
    setUserModules(userId, ["workout"]);
    const cookie = await login(USERNAME);
    const day = addDays(today(), -1);
    const path = `/api/workouts/sports/${day}/volleyball`;
    expect((await call(cookie, "PUT", path)).status).toBe(200);
    expect((await call(cookie, "PUT", path)).status).toBe(200);
    expect(workout.sports.since(userId, day)).toEqual([{ date: day, sport: "volleyball" }]);
    const { userId: otherId } = db.select().from(users).where(eq(users.username, "tester")).get()!;
    workout.sports.remove(otherId, day, "volleyball");
    expect(workout.sports.since(userId, day)).toHaveLength(1);
    expect((await call(cookie, "DELETE", path)).status).toBe(200);
    expect(workout.sports.since(userId, day)).toEqual([]);
  });

  it("rejects unknown sports, impossible dates and days outside the range", async () => {
    setUserModules(userId, ["workout"]);
    const cookie = await login(USERNAME);
    for (const path of [
      `${today()}/curling`,
      "2026-02-30/padel",
      `${addDays(today(), 1)}/padel`,
      `${addDays(today(), -400)}/padel`,
    ]) {
      expect((await call(cookie, "PUT", `/api/workouts/sports/${path}`)).status).toBe(400);
    }
    expect((await call("", "PUT", `/api/workouts/sports/${today()}/padel`)).status).toBe(401);
  });

  it("offers the first two workout templates in the user's own order", () => {
    for (const [index, name] of ["Third", "First", "Second"].entries()) {
      db.insert(workoutTemplates)
        .values({ userId, name, sortOrder: [2, 0, 1][index] })
        .run();
    }
    const { templates } = dashboard.planning.workout(userId, NOW);
    expect(templates.map((template) => template.name)).toEqual(["First", "Second"]);
  });

  it("counts open wishes, skips deleted items and hides lists of others", async () => {
    const at = NOW.toISOString();
    const listId = crypto.randomUUID();
    const base = { listId, createdAt: at };
    db.insert(lists)
      .values({ id: listId, userId, kind: "wishlist", name: "Wensen", color: "teal", position: 0, createdAt: at })
      .run();
    db.insert(listItems)
      .values([
        { ...base, id: crypto.randomUUID(), title: "Open", position: 0 },
        { ...base, id: crypto.randomUUID(), title: "Done", position: 1, status: "done" },
        { ...base, id: crypto.randomUUID(), title: "Deleted", position: 2, deletedAt: at },
      ])
      .run();
    expect(dashboard.library.lists(userId)).toMatchObject({ total: 1, lists: [{ name: "Wensen", count: 1 }] });
    const { userId: otherId } = db.select().from(users).where(eq(users.username, "tester")).get()!;
    expect(dashboard.library.lists(otherId).lists.map((list) => list.id)).not.toContain(listId);
  });

  it("shows the most recently added watchlist movies", () => {
    for (let i = 1; i <= 7; i++) {
      db.insert(movieEntries)
        .values({
          userId,
          tconst: `tt000000${i}`,
          title: `Movie ${i}`,
          onWatchlist: true,
          watchlistAddedAt: i,
          createdAt: i,
          updatedAt: i,
        })
        .run();
    }
    const movies = dashboard.library.movies(userId);
    expect(movies.watchlist).toBe(7);
    expect(movies.posters.map((poster) => poster.title)).toEqual([7, 6, 5, 4, 3].map((n) => `Movie ${n}`));
  });

  it("calculates calendar ranges", () => {
    expect(startOfWeek("2026-03-18")).toBe("2026-03-16");
    expect(startOfWeek("2026-03-22")).toBe("2026-03-16");
    expect(addDays("2026-03-01", -1)).toBe("2026-02-28");
    expect(lastMonths("2026-02-10", 3)).toEqual(["2025-12", "2026-01", "2026-02"]);
  });

  it("remembers the layout per user", async () => {
    const cookie = await login(USERNAME);
    const read = async (session: string) =>
      (await (await call(session, "GET", "/api/dashboard/layout")).json()) as DashboardLayout;
    expect(await read(cookie)).toEqual(EMPTY_DASHBOARD_LAYOUT);
    const layout: DashboardLayout = {
      order: ["finance", "todo"],
      sizes: { finance: "large" },
      collapsed: ["todo"],
      chartOnly: ["finance"],
    };
    for (const next of [EMPTY_DASHBOARD_LAYOUT, layout]) {
      const res = await call(cookie, "PUT", "/api/dashboard/layout", next);
      expect(res.status).toBe(200);
      expect(await res.json()).toEqual(next);
    }
    expect(await read(cookie)).toEqual(layout);
    expect(await read(await login("tester"))).toEqual(EMPTY_DASHBOARD_LAYOUT);
  });

  it("rejects an invalid layout and visitors without a login", async () => {
    const cookie = await login(USERNAME);
    for (const change of [
      { order: ["unknown"] },
      { order: ["todo", "todo"] },
      { sizes: { todo: "huge" } },
      { chartOnly: ["todo"] },
      { collapsed: undefined },
    ]) {
      const res = await call(cookie, "PUT", "/api/dashboard/layout", { ...EMPTY_DASHBOARD_LAYOUT, ...change });
      expect(res.status).toBe(400);
    }
    const stripped = await call(cookie, "PUT", "/api/dashboard/layout", {
      ...EMPTY_DASHBOARD_LAYOUT,
      sizes: { unknown: "small", todo: "wide" },
    });
    expect(await stripped.json()).toEqual({ ...EMPTY_DASHBOARD_LAYOUT, sizes: { todo: "wide" } });
    expect((await call("", "GET", "/api/dashboard/layout")).status).toBe(401);
    expect((await call("", "PUT", "/api/dashboard/layout", EMPTY_DASHBOARD_LAYOUT)).status).toBe(401);
  });

  it("keeps the other modules when one of them fails", () => {
    const original = dashboard.money.finance;
    const originalError = console.error;
    console.error = () => {};
    dashboard.money.finance = () => {
      throw new Error("broken");
    };
    try {
      const result = dashboard.glances(userId, ["finance", "todo"], NOW);
      expect(result.finance).toBeUndefined();
      expect(result.todo).toBeDefined();
    } finally {
      dashboard.money.finance = original;
      console.error = originalError;
    }
  });
});
