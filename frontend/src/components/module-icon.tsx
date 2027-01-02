import {
  Activity,
  ChefHat,
  CircleCheckBig,
  Clapperboard,
  Dumbbell,
  FileUser,
  Gamepad2,
  GraduationCap,
  Heart,
  Images,
  LayoutList,
  type LucideIcon,
  Music,
  ReceiptEuro,
  Wallet,
} from "lucide-react";
import type { CSSProperties } from "react";
import type { ModuleId } from "@/lib/modules";
import { cn } from "@/lib/utils";

const MODULE_ICONS: Record<ModuleId, LucideIcon> = {
  todo: CircleCheckBig,
  finance: Wallet,
  workout: Dumbbell,
  lists: LayoutList,
  photos: Images,
  movies: Clapperboard,
  cashflow: ReceiptEuro,
  recipes: ChefHat,
  minor: GraduationCap,
  minecraft: Gamepad2,
  resume: FileUser,
  pulse: Activity,
  lyric_quotes: Music,
  you: Heart,
};

/** Bare module glyph in the current text colour. */
export function ModuleIcon({ id, className }: { id: ModuleId; className?: string }) {
  const Icon = MODULE_ICONS[id];
  return <Icon className={cn("size-5", className)} aria-hidden="true" />;
}

const BADGE_SIZES = {
  sm: "size-8 rounded-[10px] [&_svg]:size-4",
  md: "size-10 rounded-[12px] [&_svg]:size-5",
  lg: "size-20 rounded-[24px] [&_svg]:size-10",
} as const;

/** App-icon style badge: the module's identity colour with a glyph that stands out on it, the same everywhere. */
export function ModuleBadge({ id, size = "md", className }: { id: ModuleId; size?: keyof typeof BADGE_SIZES; className?: string }) {
  return (
    <span
      aria-hidden="true"
      style={{ "--badge": `var(--badge-${id})`, "--badge-ink": `var(--badge-ink-${id})` } as CSSProperties}
      className={cn("module-badge flex shrink-0 items-center justify-center text-(--badge-ink)", BADGE_SIZES[size], className)}
    >
      <ModuleIcon id={id} />
    </span>
  );
}
