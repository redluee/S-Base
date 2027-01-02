import { ACCENT_TARGETS, accentOf, type Appearance, identityOf, type Scheme } from "@backend/shared/appearance";
import { inkOn, readableAccent } from "@backend/shared/color";
import { DASHBOARD_MODULES, type DashboardModule } from "@backend/shared/dashboard";
import type { CSSProperties } from "react";

const SCHEMES: Scheme[] = ["dark", "light"];

function schemeVariables(appearance: Appearance, scheme: Scheme): string {
  const controls = ACCENT_TARGETS.map((target) => `--accent-${target}:${readableAccent(accentOf(appearance, target), scheme)}`);
  const identities = DASHBOARD_MODULES.flatMap((id) => {
    const color = identityOf(appearance, id);
    const readable = readableAccent(color, scheme);
    const badge = scheme === "dark" ? readable : color;
    return [`--module-${id}:${readable}`, `--badge-${id}:${badge}`, `--badge-ink-${id}:${inkOn(badge)}`];
  });
  return [...controls, ...identities].join(";");
}

/**
 * The accents as CSS. A page names its module with `data-module` somewhere inside it, and the whole document takes the
 * accent of that module, windows that are drawn outside the page included. Both themes are in it, so switching and
 * parts that stay dark need no script.
 */
export function appearanceCss(appearance: Appearance): string {
  return [
    ...SCHEMES.map((scheme) => `[data-theme="${scheme}"]{${schemeVariables(appearance, scheme)}}`),
    "html[data-theme],html [data-theme]{--sb-brand:var(--accent-app)}",
    ...DASHBOARD_MODULES.map((id) => {
      const inside = `html:has([data-module="${id}"])`;
      return `${inside},${inside} [data-theme]{--sb-brand:var(--accent-${id})}`;
    }),
  ].join("\n");
}

/** Gives an element the identity colour of a module as `--module-color`. */
export function moduleColor(id: DashboardModule): CSSProperties {
  return { "--module-color": `var(--module-${id})` } as CSSProperties;
}
