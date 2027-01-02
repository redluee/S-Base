import type { Scheme, ThemeChoice } from "@backend/shared/appearance";

/** Remembers the theme on this device, for pages that do not know the user: the login page and the error page. */
export const THEME_COOKIE = "sbase-theme";

/** The ground of the page, for the bar of the browser. */
export const PAGE_COLOR: Record<Scheme, string> = { dark: "#000000", light: "#f3f3f5" };

/** What the server draws. With `system` the script below corrects it before anything is painted. */
export const initialScheme = (choice: ThemeChoice): Scheme => (choice === "light" ? "light" : "dark");

export const LIGHT_QUERY = "(prefers-color-scheme: light)";

export const THEME_SCRIPT = `(()=>{const r=document.documentElement;if(r.dataset.themeChoice==="system")r.dataset.theme=matchMedia("${LIGHT_QUERY}").matches?"light":"dark"})()`;
