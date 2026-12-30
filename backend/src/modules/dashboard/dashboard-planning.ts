import { and, eq, isNotNull } from "drizzle-orm";
import db from "../../db/client";
import { workoutSessions } from "../../db/schema";
import { daysBetween, parseDateString, today } from "../../shared/dates";
import type { DashboardMinor, DashboardTask, DashboardTodo, DashboardWorkout } from "../../types/dashboard";
import type { TodoTask } from "../../types/todo";
import type { MinorService } from "../minor";
import type { TodoService } from "../todo";
import type { WorkoutService } from "../workout";
import { addDays, startOfWeek } from "./dashboard-dates";

export const DASHBOARD_TASK_LIMIT = 6;
export const DASHBOARD_TEMPLATE_LIMIT = 2;

function urgency(task: Pick<TodoTask, "dueDate" | "flagged">, day: string): number {
  if (task.dueDate && task.dueDate <= day) return 0;
  return task.flagged ? 1 : 2;
}

export function sortByUrgency<T extends Pick<TodoTask, "dueDate" | "flagged">>(tasks: T[], day: string): T[] {
  return [...tasks].sort((a, b) => {
    const rank = urgency(a, day) - urgency(b, day);
    if (rank !== 0) return rank;
    return urgency(a, day) === 0 ? (a.dueDate ?? "").localeCompare(b.dueDate ?? "") : 0;
  });
}

export class DashboardPlanning {
  constructor(
    private readonly todoService: TodoService,
    private readonly workoutService: WorkoutService,
    private readonly minorService: MinorService,
  ) {}

  todo(userId: number, now: Date): DashboardTodo {
    const day = today(now);
    const { tasks, categories } = this.todoService.tasks.snapshot(userId);
    const colors = new Map(categories.map((category) => [category.id, category.color]));
    const toDashboardTask = ({ id, title, dueDate, flagged, categoryId }: TodoTask): DashboardTask => ({
      id,
      title,
      dueDate,
      flagged,
      color: categoryId === null ? null : (colors.get(categoryId) ?? null),
    });
    return {
      open: tasks.length,
      overdue: tasks.filter((task) => task.dueDate !== null && task.dueDate < day).length,
      today: tasks.filter((task) => task.dueDate === day).length,
      tasks: sortByUrgency(tasks, day).slice(0, DASHBOARD_TASK_LIMIT).map(toDashboardTask),
    };
  }

  workout(userId: number, now: Date): DashboardWorkout {
    const monday = startOfWeek(today(now));
    const lastSevenDays = addDays(today(now), -6);
    const completedDays = db
      .select({ completedAt: workoutSessions.completedAt })
      .from(workoutSessions)
      .where(and(eq(workoutSessions.userId, userId), isNotNull(workoutSessions.completedAt)))
      .all()
      .flatMap(({ completedAt }) => (completedAt ? [today(parseDateString(completedAt))] : []));
    return {
      active: this.workoutService.sessions.list(userId, "active")[0] ?? null,
      week: Array.from({ length: 7 }, (_, index) => {
        const date = addDays(monday, index);
        return { date, count: completedDays.filter((completed) => completed === date).length };
      }),
      sports: this.workoutService.sports.since(userId, monday < lastSevenDays ? monday : lastSevenDays),
      sportList: this.workoutService.sports.all(userId),
      lastSportId: this.workoutService.sports.lastSportId(userId),
      templates: this.workoutService.templates
        .list(userId)
        .slice(0, DASHBOARD_TEMPLATE_LIMIT)
        .map(({ templateId, name, icon, targetMuscleGroups }) => ({ templateId, name, icon, targetMuscleGroups })),
    };
  }

  minor(userId: number, now: Date): DashboardMinor {
    const { activeSprint, daysUntilShowAndGrow } = this.minorService.dashboard.getStats(userId);
    if (!activeSprint) return { sprint: null, progress: 0, daysUntilShowAndGrow: null };
    const { id, name, startDate, endDate } = activeSprint;
    const length = Math.max(1, daysBetween(startDate, endDate));
    const progress = Math.min(1, Math.max(0, daysBetween(startDate, today(now)) / length));
    return { sprint: { id, name, startDate, endDate }, progress, daysUntilShowAndGrow };
  }
}
