import type { ModuleName } from "@backend/auth/modules";
import type { DashboardModule } from "@backend/shared/dashboard";

export type ModuleId = DashboardModule;

export interface AppModule {
  id: ModuleId;
  title: string;
  subtitle: string;
  permissions: ModuleName[];
  href: string;
  external?: boolean;
}

export const MODULES: AppModule[] = [
  {
    id: "todo",
    title: "Get Shit Done",
    subtitle: "todo.dashboardSubtitle",
    permissions: ["todo"],
    href: "/todo",
  },
  {
    id: "finance",
    title: "finance.title",
    subtitle: "finance.dashboardSubtitle",
    permissions: ["finance"],
    href: "/finance",
  },
  {
    id: "workout",
    title: "Workout Studio",
    subtitle: "Kracht & conditie",
    permissions: ["workout"],
    href: "/workouts",
  },
  {
    id: "lists",
    title: "Lijstjes",
    subtitle: "lists.dashboardSubtitle",
    permissions: ["lists"],
    href: "/lists",
  },
  {
    id: "photos",
    title: "Momenten",
    subtitle: "photos.dashboardSubtitle",
    permissions: ["photos"],
    href: "/photos",
  },
  {
    id: "movies",
    title: "Filmavond",
    subtitle: "movies.dashboardSubtitle",
    permissions: ["movies"],
    href: "/movies",
  },
  {
    id: "cashflow",
    title: "Cashflow",
    subtitle: "Facturatie & financieel overzicht",
    permissions: ["cashflow"],
    href: "/cashflow",
  },
  {
    id: "recipes",
    title: "Taste Tracker",
    subtitle: "Recipes & Wines",
    permissions: ["recipes"],
    href: "/recipes",
  },
  {
    id: "minor",
    title: "Minor Tracker",
    subtitle: "Sprints & Log",
    permissions: ["minor"],
    href: "/minor",
  },
  {
    id: "minecraft",
    title: "Lobby Control",
    subtitle: "Game servers",
    permissions: ["minecraft", "minecraft:monitor"],
    href: "/games/minecraft",
  },
  {
    id: "resume",
    title: "CV Builder",
    subtitle: "Resume & PDF",
    permissions: ["resume"],
    href: "/resume",
  },
  {
    id: "pulse",
    title: "Pulse",
    subtitle: "Monitoring & beheer",
    permissions: ["pulse"],
    href: "/pulse",
  },
  {
    id: "lyric_quotes",
    title: "Lyric Quotes",
    subtitle: "Quotes",
    permissions: ["lyric_quotes"],
    href: "https://stevenheijn.nl/lyric_quotes/",
    external: true,
  },
  {
    id: "you",
    title: "You",
    subtitle: "Persoonlijk",
    permissions: ["you"],
    href: "https://stevenheijn.nl/you",
    external: true,
  },
];

export const PROTECTED_PATH_PREFIXES = [
  "/dashboard",
  "/settings",
  ...MODULES.filter((m) => !m.external).map((m) => `/${m.href.split("/")[1]}`),
];

export function moduleById(id: ModuleId): AppModule {
  return MODULES.find((m) => m.id === id)!;
}

export function moduleForPath(pathname: string): AppModule | undefined {
  return MODULES.find((m) => !m.external && (pathname === m.href || pathname.startsWith(`${m.href}/`)));
}

export function canOpen(module: AppModule, userModules: string[]): boolean {
  return module.permissions.some((p) => userModules.includes(p));
}
