"use client";

import { useEffect, useState } from "react";
import { MATCH_PERCENT_MAX, MATCH_PERCENT_MIN } from "@backend/shared/movies";
import { t } from "@/lib/lang";
import { cx } from "./ui";

export interface MatchRingProps {
  /** Match percent, 1–99. */
  percent: number;
  size?: "sm" | "lg";
  className?: string;
}

const RADIUS = 30;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

/** Ring that fills to the match percent (animates in, respects reduced motion), the number in the middle. */
export function MatchRing({ percent, size = "lg", className = "" }: MatchRingProps) {
  const value = Math.min(MATCH_PERCENT_MAX, Math.max(MATCH_PERCENT_MIN, Math.round(percent)));
  const [filled, setFilled] = useState(false);
  useEffect(() => {
    const frame = requestAnimationFrame(() => setFilled(true));
    return () => cancelAnimationFrame(frame);
  }, []);
  const offset = CIRCUMFERENCE * (1 - (filled ? value : 0) / 100);
  const large = size === "lg";
  return (
    <div
      role="img"
      aria-label={t("movies.matchRing.label", { percent: String(value) })}
      className={cx("relative grid shrink-0 place-items-center", large ? "size-[72px]" : "size-12", className)}
    >
      <svg viewBox="0 0 72 72" aria-hidden="true" className="absolute inset-0 size-full -rotate-90">
        <circle cx="36" cy="36" r={RADIUS} fill="none" strokeWidth="8" className="stroke-mov-raised" />
        <circle
          cx="36"
          cy="36"
          r={RADIUS}
          fill="none"
          strokeWidth="8"
          strokeLinecap="round"
          strokeDasharray={CIRCUMFERENCE}
          strokeDashoffset={offset}
          className="stroke-mov-accent transition-[stroke-dashoffset] duration-[1200ms] ease-mov-bounce"
        />
      </svg>
      <span aria-hidden="true" className={cx("mov-num relative text-mov-strong", large ? "text-lg" : "text-xs")}>
        {value}
        <span className={large ? "text-xs" : "text-[9px]"}>%</span>
      </span>
    </div>
  );
}
