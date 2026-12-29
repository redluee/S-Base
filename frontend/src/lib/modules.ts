import type { ModuleName } from "@backend/auth/modules";
import type { DashboardModule } from "@backend/shared/dashboard";

export type ModuleId = DashboardModule;

export interface AppModule {
  id: ModuleId;
  title: string;
  subtitle: string;
  permissions: ModuleName[];
  /** Identity colour: one hue per module at equal lightness (oklch L 0.79), so no module outshines another. */
  accentColor: string;
  href: string;
  external?: boolean;
}

export const MODULES: AppModule[] = [
  {
    id: "todo",
    title: "Get Shit Done",
    subtitle: "todo.dashboardSubtitle",
    permissions: ["todo"],
    accentColor: "#00e3a4",
    href: "/todo",
  },
  {
    id: "finance",
    title: "finance.title",
    subtitle: "finance.dashboardSubtitle",
    permissions: ["finance"],
    accentColor: "#1dcef8",
    href: "/finance",
  },
  {
    id: "workout",
    title: "Workout Studio",
    subtitle: "Kracht & conditie",
    permissions: ["workout"],
    accentColor: "#fea06e",
    href: "/workouts",
  },
  {
    id: "lists",
    title: "Lijstjes",
    subtitle: "lists.dashboardSubtitle",
    permissions: ["lists"],
    accentColor: "#d6ba14",
    href: "/lists",
  },
  {
    id: "photos",
    title: "Momenten",
    subtitle: "photos.dashboardSubtitle",
    permissions: ["photos"],
    accentColor: "#adc94a",
    href: "/photos",
  },
  {
    id: "movies",
    title: "Filmavond",
    subtitle: "movies.dashboardSubtitle",
    permissions: ["movies"],
    accentColor: "#fe9b92",
    href: "/movies",
  },
  {
    id: "cashflow",
    title: "Cashflow",
    subtitle: "Facturatie & financieel overzicht",
    permissions: ["cashflow"],
    accentColor: "#88bffc",
    href: "/cashflow",
  },
  {
    id: "recipes",
    title: "Taste Tracker",
    subtitle: "Recipes & Wines",
    permissions: ["recipes"],
    accentColor: "#f7a921",
    href: "/recipes",
  },
  {
    id: "minor",
    title: "Minor Tracker",
    subtitle: "Sprints & Log",
    permissions: ["minor"],
    accentColor: "#b3b1ff",
    href: "/minor",
  },
  {
    id: "minecraft",
    title: "Lobby Control",
    subtitle: "Game servers",
    permissions: ["minecraft", "minecraft:monitor"],
    accentColor: "#85d269",
    href: "/games/minecraft",
  },
  {
    id: "resume",
    title: "CV Builder",
    subtitle: "Resume & PDF",
    permissions: ["resume"],
    accentColor: "#fb8fde",
    href: "/resume",
  },
  {
    id: "pulse",
    title: "Pulse",
    subtitle: "Monitoring & beheer",
    permissions: ["pulse"],
    accentColor: "#c4c8cf",
    href: "/pulse",
  },
  {
    id: "lyric_quotes",
    title: "Lyric Quotes",
    subtitle: "Quotes",
    permissions: ["lyric_quotes"],
    accentColor: "#da9efe",
    href: "https://stevenheijn.nl/lyric_quotes/",
    external: true,
  },
  {
    id: "you",
    title: "You",
    subtitle: "Persoonlijk",
    permissions: ["you"],
    accentColor: "#fe97b0",
    href: "https://stevenheijn.nl/you",
    external: true,
  },
];

export const PROTECTED_PATH_PREFIXES = [
  "/dashboard",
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
