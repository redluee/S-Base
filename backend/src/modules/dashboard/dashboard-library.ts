import { and, asc, count, eq, isNull, sql } from "drizzle-orm";
import db from "../../db/client";
import { listItems, lists, recipes, wines } from "../../db/schema";
import { today } from "../../shared/dates";
import type { DashboardLists, DashboardMovies, DashboardRecipes, DashboardResume } from "../../types/dashboard";
import type { MoviesService } from "../movies";
import type { ResumeService } from "../resume";

export const DASHBOARD_LIST_LIMIT = 5;
export const DASHBOARD_POSTER_LIMIT = 5;

export class DashboardLibrary {
  constructor(
    private readonly moviesService: MoviesService,
    private readonly resumeService: ResumeService,
  ) {}

  lists(userId: number): DashboardLists {
    const own = and(eq(lists.userId, userId), isNull(lists.deletedAt));
    const rows = db
      .select({
        id: lists.id,
        name: lists.name,
        kind: lists.kind,
        color: lists.color,
        icon: lists.icon,
        count: sql<number>`count(CASE WHEN ${lists.kind} != 'wishlist' OR ${listItems.status} != 'done' THEN ${listItems.id} END)`,
      })
      .from(lists)
      .leftJoin(listItems, and(eq(listItems.listId, lists.id), isNull(listItems.deletedAt)))
      .where(own)
      .groupBy(lists.id)
      .orderBy(asc(lists.position))
      .all();
    return { total: rows.length, lists: rows.slice(0, DASHBOARD_LIST_LIMIT) };
  }

  movies(userId: number): DashboardMovies {
    return {
      watchlist: this.moviesService.library.counts(userId).watchlist,
      watchedThisYear: this.moviesService.library.stats(userId, "year").thisYear,
      posters: this.moviesService.library
        .latestWatchlist(userId, DASHBOARD_POSTER_LIMIT)
        .map(({ tconst, title, posterPath }) => ({ tconst, title, posterPath })),
    };
  }

  recipes(userId: number, now: Date): DashboardRecipes {
    const candidates = db
      .select({ id: recipes.recipeId, name: recipes.name, kitchen: recipes.kitchen, cookingTime: recipes.cookingTime })
      .from(recipes)
      .where(eq(recipes.status, "to try"))
      .orderBy(asc(recipes.recipeId))
      .all();
    const dayNumber = Math.floor(Date.parse(`${today(now)}T00:00:00Z`) / 86_400_000);
    return {
      recipes: db.select({ n: count() }).from(recipes).get()?.n ?? 0,
      wines: db.select({ n: count() }).from(wines).where(eq(wines.userId, userId)).get()?.n ?? 0,
      toTry: candidates.length,
      suggestion: candidates.length > 0 ? candidates[dayNumber % candidates.length] : null,
    };
  }

  resume(userId: number): DashboardResume {
    const [latest, ...others] = this.resumeService.resumes.list(userId);
    if (!latest) return { count: 0, latest: null };
    return {
      count: others.length + 1,
      latest: { id: latest.id, name: latest.name, updatedAt: latest.updatedAt },
    };
  }
}
