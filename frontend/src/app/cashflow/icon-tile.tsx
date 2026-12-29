import type { ComponentType } from "react";
import { cn } from "@/lib/utils";
import { clientHue, type Hue, INK, initials, type Look, SOLID, TINT } from "./hues";

const SIZES = {
  sm: "size-8 rounded-[10px] [&>svg]:size-4",
  md: "size-10 rounded-[13px] [&>svg]:size-5",
  lg: "size-12 rounded-fin-tile [&>svg]:size-6",
};
type TileSize = keyof typeof SIZES;

/** An icon in its own colour in front of a row or a heading. No box around it: in a list those would repeat on every line. */
export function RowIcon({ icon: Icon, hue, className }: Look & { className?: string }) {
  return (
    <span aria-hidden="true" className={cn("flex w-6 shrink-0 justify-center transition-colors duration-300 [&>svg]:size-5.5", INK[hue], className)}>
      <Icon strokeWidth={2} />
    </span>
  );
}

/** An icon on a tint of its own colour, for what a page or a window is about. It says at a glance what the words next to it say, so it has no name of its own. */
export function IconTile({ icon: Icon, hue, size = "md", solid = false, className }: {
  icon: ComponentType<{ strokeWidth?: number }>;
  hue: Hue;
  size?: TileSize;
  /** For what is chosen. */
  solid?: boolean;
  className?: string;
}) {
  return (
    <span
      aria-hidden="true"
      className={cn("flex shrink-0 items-center justify-center transition-colors duration-300", SIZES[size], solid ? SOLID[hue] : TINT[hue], className)}
    >
      <Icon strokeWidth={2.2} />
    </span>
  );
}

const AVATARS = { sm: "size-8 text-xs", md: "size-10 text-sm", lg: "size-14 text-lg" };

/** A client as a round badge with its initials. */
export function ClientAvatar({ id, name, size = "md", className }: {
  id: number;
  name: string;
  size?: keyof typeof AVATARS;
  className?: string;
}) {
  return (
    <span
      aria-hidden="true"
      className={cn("flex shrink-0 items-center justify-center rounded-full font-fin-display font-bold", AVATARS[size], TINT[clientHue(id)], "text-fin-strong", className)}
    >
      {initials(name)}
    </span>
  );
}
