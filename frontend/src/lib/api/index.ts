import { request } from "./core";
import type { AuthUser } from "./types";
import { ingredientsApi } from "./ingredients";
import { recipesApi } from "./recipes";
import { workoutsApi } from "./workouts";
import { measurementsApi } from "./measurements";
import { winesApi } from "./wines";
import { cashflowApi } from "./cashflow";
import { pulseApi } from "./pulse";
import { minecraftApi } from "./minecraft";
import { resumeApi } from "./resume";
import { financeApi } from "./finance";
import { minorApi } from "./minor";
import { todoApi } from "./todo";
import { moviesApi } from "./movies";
import { photosApi } from "./photos";
import { listsApi } from "./lists";
import { dashboardApi } from "./dashboard";
import { appearanceApi } from "./appearance";

export const api = {
  login: (username: string, password: string) =>
    request<{ user: AuthUser }>("/auth/login", {
      method: "POST",
      body: JSON.stringify({ username, password }),
    }),

  logout: () => request<{ ok: boolean }>("/auth/logout"),

  stopImpersonate: () =>
    request<{ ok: boolean; user: AuthUser }>("/auth/stop-impersonate", {
      method: "POST",
    }),

  health: () => request<{ status: string }>("/health"),

  me: () =>
    request<{ user: AuthUser }>("/auth/me"),

  ingredients: ingredientsApi,
  recipes: recipesApi,
  workouts: workoutsApi,
  measurements: measurementsApi,
  wines: winesApi,
  cashflow: cashflowApi,
  pulse: pulseApi,
  minecraft: minecraftApi,
  resume: resumeApi,
  minor: minorApi,
  finance: financeApi,
  todo: todoApi,
  movies: moviesApi,
  lists: listsApi,
  photos: photosApi,
  dashboard: dashboardApi,
  appearance: appearanceApi,
};

export { ApiError, apiErrorMessage, isUserChanged } from "./core";
export * from "./types";
