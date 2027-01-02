import { cookies, headers } from "next/headers";
import { notFound, redirect } from "next/navigation";
import { cache } from "react";
import { type Appearance, DEFAULT_APPEARANCE, THEME_CHOICES } from "@backend/shared/appearance";
import { THEME_COOKIE } from "@/lib/theme";
import { canOpen, moduleById, type ModuleId } from "@/lib/modules";
import { BACKEND_API_URL, SESSION_COOKIE } from "@/lib/backend";
import { createCashflowApi } from "@/lib/api/cashflow";
import { createMeasurementsApi } from "@/lib/api/measurements";
import { createMinecraftApi } from "@/lib/api/minecraft";
import { createPulseApi } from "@/lib/api/pulse";
import { createMinorApi } from "@/lib/api/minor";
import { createRecipesApi } from "@/lib/api/recipes";
import { createResumeApi } from "@/lib/api/resume";
import { createWinesApi } from "@/lib/api/wines";
import { createWorkoutsApi } from "@/lib/api/workouts";
import { createTodoApi } from "@/lib/api/todo";
import { createMoviesApi } from "@/lib/api/movies";
import { createPhotosApi } from "@/lib/api/photos";
import { createListsApi } from "@/lib/api/lists";
import { createDashboardApi } from "@/lib/api/dashboard";
import { createAppearanceApi } from "@/lib/api/appearance";
import type { AuthUser } from "@/lib/api";
import { loginPath, RETURN_TO_HEADER } from "@/lib/login-redirect";


async function serverFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const cookieStore = await cookies();
  const sessionId = cookieStore.get(SESSION_COOKIE)?.value;
  const cookieHeader = sessionId ? `${SESSION_COOKIE}=${sessionId}` : "";

  const res = await fetch(`${BACKEND_API_URL}${path}`, {
    ...init,
    cache: "no-store",
    headers: {
      "Content-Type": "application/json",
      ...(cookieHeader ? { Cookie: cookieHeader } : {}),
      ...init?.headers,
    },
  });

  if (!res.ok) {
    const text = await res.text();
    throw new ServerApiError(text || res.statusText, res.status);
  }
  return res.json();
}

export class ServerApiError extends Error {
  status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = "ServerApiError";
    this.status = status;
  }
}

export async function notFoundOn404<T>(promise: Promise<T>): Promise<T> {
  try {
    return await promise;
  } catch (error) {
    if (error instanceof ServerApiError && error.status === 404) notFound();
    throw error;
  }
}

export async function getCurrentUser(): Promise<AuthUser | null> {
  try {
    return (await serverApi.me()).user;
  } catch (error) {
    if (error instanceof ServerApiError && error.status === 401) return null;
    throw error;
  }
}

export async function requireUser(): Promise<AuthUser> {
  const user = await getCurrentUser();
  if (!user) redirect(loginPath((await headers()).get(RETURN_TO_HEADER)));
  return user;
}

export async function requireModuleUser(id: ModuleId): Promise<AuthUser> {
  const user = await requireUser();
  if (!canOpen(moduleById(id), user.modules)) redirect("/dashboard");
  return user;
}

/** The look of the app. Never in the way: without a user, or without a server, it is the theme last used on this device. */
export const getAppearance = cache(async (): Promise<Appearance> => {
  const cookieStore = await cookies();
  if (cookieStore.get(SESSION_COOKIE)?.value) {
    try {
      return await serverApi.appearance.get();
    } catch (error) {
      if (!(error instanceof ServerApiError && error.status === 401)) console.error("Could not load the appearance:", error);
    }
  }
  const remembered = cookieStore.get(THEME_COOKIE)?.value;
  return { ...DEFAULT_APPEARANCE, theme: THEME_CHOICES.find((choice) => choice === remembered) ?? DEFAULT_APPEARANCE.theme };
});

export const serverApi = {
  me: () => serverFetch<{ user: AuthUser }>("/auth/me"),

  recipes: createRecipesApi(serverFetch),

  workouts: createWorkoutsApi(serverFetch),

  measurements: createMeasurementsApi(serverFetch),

  wines: createWinesApi(serverFetch),

  cashflow: createCashflowApi(serverFetch),

  pulse: createPulseApi(serverFetch),
  minecraft: createMinecraftApi(serverFetch),
  resume: createResumeApi(serverFetch),
  minor: createMinorApi(serverFetch),
  todo: createTodoApi(serverFetch),
  movies: createMoviesApi(serverFetch),
  lists: createListsApi(serverFetch),
  photos: createPhotosApi(serverFetch),
  dashboard: createDashboardApi(serverFetch),
  appearance: createAppearanceApi(serverFetch),
};
