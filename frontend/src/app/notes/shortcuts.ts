import { SCREENS, type Screen } from "./screen-state";

export type ShortcutAction = { kind: "screen"; screen: Screen } | { kind: "toggleHints" };

export interface KeyInput {
  key: string;
  ctrlKey?: boolean;
  metaKey?: boolean;
  altKey?: boolean;
  target?: { tagName?: string; isContentEditable?: boolean } | null;
}

const TYPING_TAGS = ["INPUT", "TEXTAREA", "SELECT"];

export function isTypingTarget(target: KeyInput["target"]): boolean {
  if (!target) return false;
  return Boolean(target.isContentEditable) || TYPING_TAGS.includes((target.tagName ?? "").toUpperCase());
}

export function mapShortcut(input: KeyInput): ShortcutAction | null {
  if (input.ctrlKey || input.metaKey || input.altKey || isTypingTarget(input.target)) return null;
  if (input.key === "?") return { kind: "toggleHints" };
  if (input.key === "n") return { kind: "screen", screen: "capture" };
  const index = Number(input.key) - 1;
  if (Number.isInteger(index) && index >= 0 && index < SCREENS.length) return { kind: "screen", screen: SCREENS[index] };
  return null;
}

export function shortcutKey(screen: Screen): string {
  return String(SCREENS.indexOf(screen) + 1);
}
