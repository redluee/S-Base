"use client";

import { useEffect, useId, useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import { linePath, nearestIndex } from "@/app/workouts/(main)/exercises/progress-stats";

const W = 320;
const H = 186;
const PAD_X = 12;
const PAD_TOP = 40;
const PAD_BOTTOM = 18;

export function ProgressChart({
  values,
  positions,
  label,
  dates,
  formattedValues,
}: {
  values: number[];
  positions: number[];
  label: string;
  dates: string[];
  formattedValues: string[];
}) {
  const gradientId = useId();
  const glowId = useId();
  const rootRef = useRef<HTMLDivElement>(null);
  const [activeIndex, setActiveIndex] = useState<number | null>(null);
  const isActive = activeIndex !== null;

  useEffect(() => {
    if (!isActive) return;
    function dismiss(event: globalThis.PointerEvent) {
      if (!rootRef.current?.contains(event.target as Node)) setActiveIndex(null);
    }
    document.addEventListener("pointerdown", dismiss);
    return () => document.removeEventListener("pointerdown", dismiss);
  }, [isActive]);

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

  const lastIndex = values.length - 1;
  const active = activeIndex !== null ? points[activeIndex] : undefined;
  const readoutIndex = active ? activeIndex! : lastIndex;

  function selectAt(event: PointerEvent<HTMLDivElement>) {
    const { left, width } = event.currentTarget.getBoundingClientRect();
    const x = ((event.clientX - left) / width) * W;
    setActiveIndex(nearestIndex(positions, (x - PAD_X) / (W - PAD_X * 2)));
  }

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    const target = {
      ArrowLeft: active ? readoutIndex - 1 : lastIndex,
      ArrowRight: readoutIndex + 1,
      Home: 0,
      End: lastIndex,
    }[event.key];
    if (target === undefined) return;
    event.preventDefault();
    setActiveIndex(Math.min(lastIndex, Math.max(0, target)));
  }

  return (
    <div
      ref={rootRef}
      role="slider"
      tabIndex={0}
      aria-label={label}
      aria-valuemin={1}
      aria-valuemax={values.length}
      aria-valuenow={readoutIndex + 1}
      aria-valuetext={`${dates[readoutIndex]}: ${formattedValues[readoutIndex]}`}
      onPointerDown={selectAt}
      onPointerMove={selectAt}
      onPointerLeave={(event) => {
        if (event.pointerType === "mouse") setActiveIndex(null);
      }}
      onPointerCancel={() => setActiveIndex(null)}
      onKeyDown={handleKeyDown}
      onBlur={() => setActiveIndex(null)}
      className="relative cursor-crosshair touch-pan-y select-none rounded-xl outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      <svg viewBox={`0 0 ${W} ${H}`} className="block w-full h-auto overflow-visible" aria-hidden="true">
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
        {active && (
          <>
            <line x1={active.x} x2={active.x} y1={active.y} y2={H} stroke="rgba(255,255,255,0.3)" />
            <circle cx={active.x} cy={active.y} r="5" fill="var(--color-brand)" stroke="var(--color-card)" strokeWidth="2" />
          </>
        )}
      </svg>
      {active && (
        <div
          aria-hidden="true"
          className="pointer-events-none absolute whitespace-nowrap rounded-lg bg-zinc-800 px-2.5 py-1 text-xs tabular-nums text-muted-foreground"
          style={{
            left: `${(active.x / W) * 100}%`,
            top: `${(active.y / H) * 100}%`,
            transform: `translate(-${(active.x / W) * 100}%, calc(-100% - 10px))`,
          }}
        >
          <span className="mr-1.5 text-sm font-medium text-foreground">{formattedValues[readoutIndex]}</span>
          {dates[readoutIndex]}
        </div>
      )}
    </div>
  );
}
