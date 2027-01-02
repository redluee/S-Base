/** A stored colour as text, line or fill with `text-zinc-950` on it: capped in lightness in the light theme. */
export function readableColor(color: string): string {
  return `oklch(from ${color} min(l, var(--sb-type-lightest, 1)) c h)`;
}
