import type { DashboardMovies } from "@backend/types/dashboard";
import { tmdbImageUrl } from "@backend/shared/movies";
import { Clapperboard } from "lucide-react";
import type { CSSProperties } from "react";
import { cn } from "@/lib/utils";

const CHART_WIDTH = 300;
const CHART_HEIGHT = 100;

/** Single-series trend in the module colour with its last point marked; the tile's text gives the numbers. */
export function Sparkline({ points, label }: { points: number[]; label: string }) {
  if (points.length < 2) return null;
  const min = Math.min(...points);
  const range = Math.max(...points) - min;
  const y = (value: number) => (range === 0 ? CHART_HEIGHT / 2 : 8 + (1 - (value - min) / range) * (CHART_HEIGHT - 24));
  const line = points
    .map((value, index) => `${index === 0 ? "M" : "L"}${((index / (points.length - 1)) * CHART_WIDTH).toFixed(1)},${y(value).toFixed(1)}`)
    .join(" ");
  return (
    <div role="img" aria-label={label} className="relative size-full pr-1.5">
      <svg
        viewBox={`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`}
        preserveAspectRatio="none"
        className="size-full overflow-visible text-(--module-color)"
        aria-hidden="true"
      >
        <defs>
          <linearGradient id="dash-balance" x1="0" x2="0" y1="0" y2="1">
            <stop offset="0" stopColor="currentColor" stopOpacity="0.28" />
            <stop offset="1" stopColor="currentColor" stopOpacity="0" />
          </linearGradient>
        </defs>
        <path d={`${line} V${CHART_HEIGHT} H0 Z`} fill="url(#dash-balance)" className="dash-area" />
        <path d={line} fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" vectorEffect="non-scaling-stroke" className="dash-line" />
      </svg>
      <span
        className="dash-area absolute right-0 size-2.5 -translate-y-1/2 rounded-full bg-(--module-color) ring-2 ring-card"
        style={{ top: `${y(points[points.length - 1])}%` }}
      />
    </div>
  );
}

/** Bars per period, the current one in full colour. Empty periods keep a stub so the rhythm stays readable. */
export function Bars({ values, label }: { values: number[]; label: string }) {
  const max = Math.max(1, ...values);
  return (
    <div role="img" aria-label={label} className="flex size-full items-end gap-1">
      {values.map((value, index) => (
        <span
          key={index}
          className={cn(
            "dash-bar min-h-1 max-w-6 flex-1 rounded-t-[4px]",
            value <= 0 ? "bg-white/10" : index === values.length - 1 ? "bg-(--module-color)" : "bg-(--module-color)/45",
          )}
          style={{ height: `${Math.max(0, value / max) * 100}%`, "--bar": index } as CSSProperties}
        />
      ))}
    </div>
  );
}

const WEEKDAY_LETTERS = ["M", "D", "W", "D", "V", "Z", "Z"];

/** Monday to Sunday; trained days are filled, today is marked by its letter and, until trained, a ring. */
export function WeekDots({ counts, todayIndex, label }: { counts: number[]; todayIndex: number; label: string }) {
  return (
    <div role="img" aria-label={label} className="flex w-full justify-between gap-1.5">
      {counts.map((count, index) => (
        <span key={index} className="flex max-w-7 flex-1 flex-col items-center gap-2">
          <span
            className={cn(
              "aspect-square w-full rounded-full",
              count > 0 ? "bg-(--module-color)" : "bg-white/10",
              index === todayIndex && count === 0 && "ring-1 ring-(--module-color)/70",
            )}
          />
          <span className={cn("text-[11px] leading-none", index === todayIndex ? "font-semibold text-foreground" : "text-muted-foreground")}>
            {WEEKDAY_LETTERS[index]}
          </span>
        </span>
      ))}
    </div>
  );
}

export function Ring({ share, label, className }: { share: number; label: string; className?: string }) {
  return (
    <svg viewBox="0 0 44 44" role="img" aria-label={label} className={cn("-rotate-90", className)}>
      <circle cx="22" cy="22" r="18" fill="none" strokeWidth="5" className="stroke-white/10" />
      <circle cx="22" cy="22" r="18" fill="none" strokeWidth="5" strokeLinecap="round" stroke="var(--module-color)" pathLength={1} strokeDasharray={`${share} 1`} opacity={share > 0 ? 1 : 0} />
    </svg>
  );
}

export function Meter({ label, percent }: { label: string; percent: number }) {
  return (
    <div className="w-full">
      <div className="mb-1.5 flex justify-between text-xs">
        <span className="text-muted-foreground">{label}</span>
        <span className="font-medium tabular-nums">{percent}%</span>
      </div>
      <div className="h-1.5 overflow-hidden rounded-full bg-white/10">
        <div className={cn("h-full rounded-full", percent >= 90 ? "bg-destructive" : "bg-(--module-color)")} style={{ width: `${percent}%` }} />
      </div>
    </div>
  );
}

/** Watchlist posters fanned like a hand of cards; the newest lies on top. */
export function PosterFan({ posters, limit, className }: { posters: DashboardMovies["posters"]; limit: number; className?: string }) {
  const shown = posters.slice(0, limit);
  return (
    <div aria-hidden="true" className="flex size-full items-center justify-center">
      <div className={cn("relative aspect-2/3", className)}>
        {shown.map((poster, index) => {
          const url = tmdbImageUrl(poster.posterPath, "w342");
          return (
            <span
              key={poster.tconst}
              style={{ "--offset": index - (shown.length - 1) / 2, zIndex: shown.length - index } as CSSProperties}
              className="dash-poster absolute inset-0 flex flex-col items-center justify-center gap-1.5 overflow-hidden rounded-lg bg-secondary p-1.5 text-center ring-1 ring-black/60"
            >
              <Clapperboard className="size-4 shrink-0 text-(--module-color)" />
              <span className="line-clamp-3 text-[10px] leading-tight text-muted-foreground">{poster.title}</span>
              {/* eslint-disable-next-line @next/next/no-img-element -- hotlinked TMDB art, as in the movies module */}
              {url && <img src={url} alt="" loading="lazy" className="absolute inset-0 size-full object-cover" />}
            </span>
          );
        })}
      </div>
    </div>
  );
}

/** A sheet of paper sticking out of the tile. */
export function PagePeek() {
  return (
    <div aria-hidden="true" className="dash-peek absolute right-4 -bottom-10 flex h-36 w-24 gap-2 rounded-lg bg-zinc-100 p-3">
      <span className="flex flex-1 flex-col gap-1.5">
        <span className="size-5 rounded-full bg-(--module-color)" />
        <span className="mt-1 h-1.5 w-full rounded-full bg-zinc-400" />
        <span className="h-1 w-full rounded-full bg-zinc-300" />
        <span className="h-1 w-4/5 rounded-full bg-zinc-300" />
        <span className="h-1 w-full rounded-full bg-zinc-300" />
        <span className="h-1 w-3/5 rounded-full bg-zinc-300" />
      </span>
      <span className="flex w-5 flex-col gap-1.5 pt-1">
        <span className="h-1 w-full rounded-full bg-(--module-color)" />
        <span className="h-1 w-full rounded-full bg-zinc-300" />
        <span className="h-1 w-2/3 rounded-full bg-zinc-300" />
      </span>
    </div>
  );
}
