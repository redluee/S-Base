import { DASHBOARD_MODULES, type DashboardModule } from "./dashboard";

export const THEME_CHOICES = ["dark", "light", "system"] as const;
export type ThemeChoice = (typeof THEME_CHOICES)[number];
export type Scheme = Exclude<ThemeChoice, "system">;

/** `app` is everything outside a module, and every module without a colour of its own. */
export const ACCENT_TARGETS = ["app", ...DASHBOARD_MODULES] as const;
export type AccentTarget = (typeof ACCENT_TARGETS)[number];

export const ACCENT_PATTERN = "^#[0-9a-f]{6}$";

export interface Appearance {
  theme: ThemeChoice;
  accents: Partial<Record<AccentTarget, string>>;
}

/** Only what changes; an accent of null goes back to the standard colour. */
export interface AppearanceChange {
  theme?: ThemeChoice;
  accents?: Partial<Record<AccentTarget, string | null>>;
}

export const DEFAULT_APPEARANCE: Appearance = { theme: "dark", accents: {} };

export const BRAND_COLOR = "#00e3a4";

/** Identity colour: one hue per module at equal lightness (oklch L 0.79), so no module outshines another. */
export const IDENTITY_COLORS: Record<DashboardModule, string> = {
  todo: "#00e3a4",
  finance: "#1dcef8",
  workout: "#fea06e",
  lists: "#d6ba14",
  photos: "#adc94a",
  movies: "#fe9b92",
  cashflow: "#88bffc",
  recipes: "#f7a921",
  minor: "#b3b1ff",
  minecraft: "#85d269",
  resume: "#fb8fde",
  pulse: "#c4c8cf",
  lyric_quotes: "#da9efe",
  you: "#fe97b0",
};

export const ACCENT_PRESETS = [
  "#00e3a4",
  "#85d269",
  "#adc94a",
  "#d6ba14",
  "#f7a921",
  "#fea06e",
  "#ff6b5e",
  "#fe97b0",
  "#fb8fde",
  "#da9efe",
  "#9d8cff",
  "#5b9dff",
  "#1dcef8",
  "#c4c8cf",
] as const;

export function mergeAppearance(current: Appearance, change: AppearanceChange): Appearance {
  const accents = { ...current.accents };
  for (const target of ACCENT_TARGETS) {
    const color = change.accents?.[target];
    if (color === null) delete accents[target];
    else if (color !== undefined) accents[target] = color;
  }
  return { theme: change.theme ?? current.theme, accents };
}

/** The colour of the controls inside a module. */
export function accentOf(appearance: Appearance, target: AccentTarget): string {
  return appearance.accents[target] ?? appearance.accents.app ?? BRAND_COLOR;
}

/** The colour that stands for a module: its badge, tile and charts on the dashboard. */
export function identityOf(appearance: Appearance, module: DashboardModule): string {
  return appearance.accents[module] ?? IDENTITY_COLORS[module];
}
