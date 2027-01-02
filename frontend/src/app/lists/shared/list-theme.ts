import { todoColorHex } from "@backend/shared/todo";
import type { SList } from "@backend/types/lists";
import { readableColor } from "@/lib/readable-color";

export function listColor(list: Pick<SList, "color">): string {
  return readableColor(todoColorHex(list.color));
}

export function tint(color: string, percent: number): string {
  return `color-mix(in srgb, ${color} ${percent}%, transparent)`;
}

export const surface = "rounded-2xl bg-card ring-1 ring-foreground/[0.06]";
export const iconButton =
  "flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground transition-[color,background-color,scale] duration-150 hover:text-foreground active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-40";
export const pillButton =
  "flex min-h-11 items-center gap-2 rounded-full bg-foreground/[0.06] px-4 text-sm text-foreground ring-1 ring-foreground/10 transition-[background-color,scale] duration-150 hover:bg-foreground/10 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-40";
