import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { AnimatedEuro } from "./animated-euro";
import { BAND, INK, type Look } from "./hues";
import { CARD, FOCUS, PRESS } from "./styles";

export const STAT_LABEL = "flex min-w-0 items-center gap-2 text-fin-meta font-medium text-fin-subtle";

/** The icon and the name of a figure, on one line above it. */
export function StatLabel({ look: { icon: Icon, hue }, children }: { look: Look; children: ReactNode }) {
  return (
    <span className={STAT_LABEL}>
      <Icon className={cn("size-[18px] shrink-0", INK[hue])} strokeWidth={2.2} aria-hidden="true" />
      <span className="min-w-0 truncate">{children}</span>
    </span>
  );
}

/** Figures that belong together, in one card: two next to each other on a phone, all of them on a desktop. */
export function StatPanel({ band, children, className }: { band?: keyof typeof BAND; children: ReactNode; className?: string }) {
  return (
    <div className={cn(CARD, "grid grid-cols-2 gap-1 p-2 max-[19rem]:grid-cols-1 in-[[role=dialog]]:bg-fin-inset", band && BAND[band], className)}>{children}</div>
  );
}

/** One figure of a `StatPanel`. With `href` it leads to what it is made of. */
export function Stat({ look, label, amount, value, note, href, className }: {
  look: Look;
  label: string;
  amount?: number;
  /** For what is not an amount of money. */
  value?: string;
  note?: ReactNode;
  href?: string;
  className?: string;
}) {
  const content = (
    <>
      <StatLabel look={look}>{label}</StatLabel>
      <span className="fin-num cf-fit text-fin-strong wrap-anywhere">{amount === undefined ? value : <AnimatedEuro amount={amount} />}</span>
      {note && <span className="text-fin-meta font-medium text-fin-muted">{note}</span>}
    </>
  );
  const cell = cn("@container flex min-w-0 flex-col gap-1.5 rounded-fin-tile px-2.5 py-2 max-[22.4rem]:px-1.5 sm:px-3", className);
  return href ? (
    <Link href={href} className={cn(cell, "hover:bg-fin-fg/6", PRESS, FOCUS)}>
      {content}
    </Link>
  ) : (
    <div className={cell}>{content}</div>
  );
}
