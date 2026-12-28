import { beforeEach, describe, expect, it } from "bun:test";
import { eq, inArray } from "drizzle-orm";
import { hashPassword } from "../auth";
import { type ModuleName, setUserModules } from "../auth/modules";
import { dashboard } from "../context";
import db from "../db/client";
import { listItems, lists, movieEntries, todoTasks, users, workoutSessions } from "../db/schema";
import { DASHBOARD_TASK_LIMIT, sortByUrgency } from "../modules/dashboard/dashboard-planning";
import { addDays, lastMonths, startOfWeek } from "../modules/dashboard/dashboard-dates";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";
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
    expect(result.finance).toEqual({ totalCents: null, changeCents: null, history: [], budget: null });
    expect(result.workout).toMatchObject({ active: null, daysAgo: null });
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

  it("counts workouts per weekday and per week", () => {
    for (const day of ["2026-03-16", "2026-03-16", "2026-03-17", "2026-03-09", "2025-01-01"]) {
      const at = `${day} 12:00:00`;
      db.insert(workoutSessions).values({ userId, startedAt: at, completedAt: at }).run();
    }
    const workout = dashboard.planning.workout(userId, NOW);
    expect(workout.week.map((entry) => entry.count)).toEqual([2, 1, 0, 0, 0, 0, 0]);
    expect(workout.week[0].date).toBe("2026-03-16");
    expect(workout.weekCounts.slice(-2)).toEqual([1, 3]);
    expect(workout.weekCounts.reduce((sum, count) => sum + count, 0)).toBe(4);
    expect(workout.daysAgo).toBe(1);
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
