"use client";

import { useEffect, useState } from "react";
import { t } from "@/lib/lang";
import { artSeed, type ArtPalette } from "./art-seed";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";
import { useReducedMotion } from "@/components/motion/use-reduced-motion";

export function recHref(tconst: string): string {
  return `/movies/movie/${encodeURIComponent(tconst)}`;
}

/** Ink colour class of the movie's art palette, for the soft decorative shapes behind a hero card. */
export const paletteInk: Record<ArtPalette, string> = {
  blue: "bg-mov-art-blue",
  pink: "bg-mov-art-pink",
  amber: "bg-mov-art-amber",
  lime: "bg-mov-art-lime",
  violet: "bg-mov-art-violet",
};

export function movieInk(tconst: string): string {
  return paletteInk[artSeed(tconst).palette];
}

/** Counts from 0 up to `target` over 1.2 s (ease-out cubic); jumps straight to it under reduced motion. */
export function useCountUp(target: number, duration = 1200): number {
  const reduced = useReducedMotion();
  const [value, setValue] = useState(0);
  useEffect(() => {
    if (reduced) return;
    let frame = 0;
    const start = performance.now();
    const tick = (now: number) => {
      const progress = Math.min(1, (now - start) / duration);
      setValue(Math.round(target * (1 - (1 - progress) ** 3)));
      if (progress < 1) frame = requestAnimationFrame(tick);
    };
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [target, duration, reduced]);
  return reduced ? target : value;
}

export function CheckIcon({ className = "size-[18px]" }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={className}>
      <path d="M5 12.5l4.5 4.5L19 7.5" stroke="currentColor" strokeWidth="2.6" fill="none" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function PlusIcon({ className = "size-[18px]" }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={className}>
      <path d="M12 5v14M5 12h14" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" />
    </svg>
  );
}

/** Round 44px watchlist toggle used on the desktop cards. */
export function SaveButton({
  title,
  saved,
  busy,
  onToggle,
  className = "",
}: {
  title: string;
  saved: boolean;
  busy: boolean;
  onToggle: () => void;
  className?: string;
}) {
  const press = usePress(busy);
  return (
    <button
      type="button"
      aria-pressed={saved}
      aria-label={t(saved ? "movies.voorJou.unsaveLabel" : "movies.voorJou.saveLabel", { title })}
      disabled={busy}
      onClick={onToggle}
      {...mergePress(press, {})}
      className={cx(
        "mov-press mov-focus flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full disabled:cursor-wait",
        saved ? "bg-mov-accent text-mov-accent-ink" : "bg-mov-raised text-mov-fg",
        className,
      )}
    >
      {saved ? <CheckIcon /> : <PlusIcon />}
    </button>
  );
}
