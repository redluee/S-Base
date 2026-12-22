"use client";

import { useEffect, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { formatNumberNl } from "@/app/workouts/number-input";
import { countUpValue } from "@/app/workouts/session/count-up";

const DURATION_MS = 700;

function useCountUp(target: number): number {
  const [display, setDisplay] = useState(target);
  const displayRef = useRef(target);

  useEffect(() => {
    const from = displayRef.current;
    if (from === target) return;
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    const start = performance.now();
    let frame = requestAnimationFrame(function step(now) {
      const progress = reducedMotion ? 1 : (now - start) / DURATION_MS;
      displayRef.current = countUpValue(from, target, progress);
      setDisplay(displayRef.current);
      if (progress < 1) frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [target]);

  return display;
}

export function ExerciseVolumeCounter({ volume }: { volume: number }) {
  const display = useCountUp(volume);
  if (volume <= 0) return null;

  return (
    <span className="ml-auto shrink-0 whitespace-nowrap text-sm font-medium tabular-nums text-brand animate-scale-in">
      <span aria-hidden="true">
        {formatNumberNl(display)} <span className="text-xs font-normal text-muted-foreground">kg</span>
      </span>
      <span className="sr-only">{`${t("Total volume")}: ${formatNumberNl(volume)} kg`}</span>
    </span>
  );
}
