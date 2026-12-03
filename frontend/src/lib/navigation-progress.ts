export const NAVIGATION_PROGRESS_DELAY_MS = 120;
export const NAVIGATION_PROGRESS_TIMEOUT_MS = 20000;
export const NAVIGATION_PROGRESS_START = 0.08;
export const NAVIGATION_PROGRESS_CEILING = 0.92;

export type NavigationClick = {
  button: number;
  metaKey: boolean;
  ctrlKey: boolean;
  shiftKey: boolean;
  altKey: boolean;
};

export type NavigationAnchor = {
  href: string;
  target: string;
  download: boolean;
};

export function startsClientNavigation(click: NavigationClick, anchor: NavigationAnchor, currentHref: string): boolean {
  if (click.button !== 0 || click.metaKey || click.ctrlKey || click.shiftKey || click.altKey) return false;
  if (anchor.download || (anchor.target !== "" && anchor.target !== "_self")) return false;
  let next: URL;
  let current: URL;
  try {
    current = new URL(currentHref);
    next = new URL(anchor.href, current);
  } catch {
    return false;
  }
  if (next.protocol !== "http:" && next.protocol !== "https:") return false;
  if (next.origin !== current.origin) return false;
  return next.pathname !== current.pathname || next.search !== current.search;
}

export function trickle(progress: number): number {
  if (progress >= NAVIGATION_PROGRESS_CEILING) return NAVIGATION_PROGRESS_CEILING;
  const step = (NAVIGATION_PROGRESS_CEILING - progress) * 0.12;
  return Math.min(NAVIGATION_PROGRESS_CEILING, progress + Math.max(step, 0.005));
}
