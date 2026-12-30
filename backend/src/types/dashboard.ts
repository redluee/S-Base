import type { KorLevel } from "../shared/cashflow";
import type { ListKind } from "../shared/lists";
import type { TodoColor, TodoIcon } from "../shared/todo";
import type { MovieSummary } from "./movies";
import type { TodoTask } from "./todo";
import type { Sport, WorkoutSession, WorkoutTemplate } from "./workout";

export type DashboardTask = Pick<TodoTask, "id" | "title" | "dueDate" | "flagged"> & { color: TodoColor | null };

export interface DashboardTodo {
  open: number;
  overdue: number;
  today: number;
  tasks: DashboardTask[];
}

export interface DashboardWorkout {
  active: WorkoutSession | null;
  week: { date: string; count: number }[];
  /** Sports logged from the Monday of this week or the last seven days, whichever starts earlier. */
  sports: { date: string; sportId: number }[];
  /** Includes hidden sports, which the sport days may still refer to. */
  sportList: Sport[];
  lastSportId: number | null;
  templates: Pick<WorkoutTemplate, "templateId" | "name" | "icon" | "targetMuscleGroups">[];
}

export interface DashboardFinance {
  totalCents: number | null;
  changeCents: number | null;
  history: number[];
}

export interface DashboardCashflow {
  openTotal: number;
  openCount: number;
  overdueCount: number;
  paidTotal: number;
  korLevel: KorLevel;
  months: { month: string; paid: number }[];
}

export interface DashboardList {
  id: string;
  name: string;
  kind: ListKind;
  color: TodoColor;
  icon: TodoIcon;
  count: number;
}

export interface DashboardLists {
  total: number;
  lists: DashboardList[];
}

export interface DashboardMovies {
  watchlist: number;
  watchedThisYear: number;
  posters: Pick<MovieSummary, "tconst" | "title" | "posterPath">[];
}

export interface DashboardRecipes {
  recipes: number;
  wines: number;
  toTry: number;
  suggestion: { id: number; name: string; kitchen: string | null; cookingTime: number | null } | null;
}

export interface DashboardMinecraft {
  servers: { slug: string; name: string; online: boolean; players: number }[];
}

export interface DashboardMinor {
  sprint: { id: number; name: string; startDate: string; endDate: string } | null;
  progress: number;
  daysUntilShowAndGrow: number | null;
}

export interface DashboardResume {
  count: number;
  latest: { id: number; name: string; updatedAt: string } | null;
}

export interface DashboardPulse {
  totalUsers: number;
  pausedUsers: number;
  memoryPercent: number;
  loadPercent: number;
  uptimeSeconds: number;
}

export interface DashboardPhotos {
  assets: number;
  suggestions: number;
  latest: { id: string; title: string; count: number; coverId: string | null } | null;
}

export interface DashboardGlances {
  todo?: DashboardTodo;
  workout?: DashboardWorkout;
  finance?: DashboardFinance;
  cashflow?: DashboardCashflow;
  lists?: DashboardLists;
  movies?: DashboardMovies;
  recipes?: DashboardRecipes;
  minecraft?: DashboardMinecraft;
  minor?: DashboardMinor;
  resume?: DashboardResume;
  pulse?: DashboardPulse;
  photos?: DashboardPhotos;
}
