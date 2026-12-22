"use client";

import { useId } from "react";
import { linePath } from "@/app/workouts/(main)/exercises/progress-stats";

const W = 320;
const H = 170;
const PAD_X = 12;
const PAD_TOP = 24;
const PAD_BOTTOM = 18;

export function ProgressChart({
  values,
  positions,
  labels,
}: {
  values: number[];
  positions: number[];
  labels: string[];
}) {
  const gradientId = useId();
  const glowId = useId();
  if (values.length === 0) return null;

  const min = Math.min(...values);
  const max = Math.max(...values);
  const span = max - min || 1;
  const points = values.map((v, i) => ({
    x: Math.round((PAD_X + positions[i] * (W - PAD_X * 2)) * 100) / 100,
    y: Math.round((H - PAD_BOTTOM - ((v - min) / span) * (H - PAD_TOP - PAD_BOTTOM)) * 100) / 100,
  }));
  const line = linePath(points);
  const area = `${line} L${points.at(-1)!.x},${H} L${points[0].x},${H} Z`;

  return (
    <svg viewBox={`0 0 ${W} ${H}`} className="w-full h-auto overflow-visible" role="img" aria-label={labels.join(", ")}>
      <defs>
        <linearGradient id={gradientId} x1="0" x2="0" y1="0" y2="1">
          <stop offset="0%" stopColor="var(--color-brand)" stopOpacity="0.35" />
          <stop offset="100%" stopColor="var(--color-brand)" stopOpacity="0" />
        </linearGradient>
        <filter id={glowId} x="-20%" y="-50%" width="140%" height="200%">
          <feGaussianBlur stdDeviation="4" result="blur" />
          <feMerge>
            <feMergeNode in="blur" />
            <feMergeNode in="SourceGraphic" />
          </feMerge>
        </filter>
      </defs>
      {[0.25, 0.5, 0.75].map((f) => (
        <line
          key={f}
          x1="0"
          x2={W}
          y1={PAD_TOP + f * (H - PAD_TOP - PAD_BOTTOM)}
          y2={PAD_TOP + f * (H - PAD_TOP - PAD_BOTTOM)}
          stroke="rgba(255,255,255,0.08)"
          strokeDasharray="2 4"
        />
      ))}
      {points.length > 1 && <path d={area} fill={`url(#${gradientId})`} />}
      {points.length > 1 && (
        <path
          d={line}
          fill="none"
          stroke="var(--color-brand)"
          strokeWidth="3"
          strokeLinecap="round"
          strokeLinejoin="round"
          filter={`url(#${glowId})`}
        />
      )}
      {points.length === 1 && <circle cx={points[0].x} cy={points[0].y} r="3" fill="var(--color-brand)" />}
    </svg>
  );
}
