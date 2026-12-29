"use client";

import { useEffect, useState } from "react";
import { SkipForward, Volume2, VolumeX } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatClock } from "@/app/workouts/duration";
import { restFillScale } from "@/app/workouts/session/rest-timer-state";

const DONE_VISIBLE_MS = 1800;
const FINAL_SECONDS = 5;

const roundButton =
  "size-11 shrink-0 inline-flex items-center justify-center rounded-full bg-white/[0.08] text-xs font-medium tabular-nums text-foreground hover:bg-white/[0.14] active:scale-95 disabled:opacity-40 transition-[background-color,scale] duration-150 cursor-pointer outline-none focus-visible:ring-3 focus-visible:ring-ring/50";

interface RestTimerBarProps {
  active: boolean;
  ended: boolean;
  secondsLeft: number;
  totalSeconds: number;
  nextSetNumber: number | null;
  onAdjust: (seconds: number) => void;
  onSkip: () => void;
  soundEnabled: boolean;
  onToggleSound: () => void;
}

export function RestTimerBar({
  active,
  ended,
  secondsLeft,
  totalSeconds,
  nextSetNumber,
  onAdjust,
  onSkip,
  soundEnabled,
  onToggleSound,
}: RestTimerBarProps) {
  const [shownSeconds, setShownSeconds] = useState(secondsLeft);
  const [shownNext, setShownNext] = useState(nextSetNumber);
  const [doneDismissed, setDoneDismissed] = useState(false);

  // Keep the last values on screen while the bar slides out
  if (active && shownSeconds !== secondsLeft) setShownSeconds(secondsLeft);
  if ((active || ended) && nextSetNumber !== null && shownNext !== nextSetNumber) setShownNext(nextSetNumber);
  if (active && doneDismissed) setDoneDismissed(false);

  useEffect(() => {
    if (!ended) return;
    const timer = setTimeout(() => setDoneDismissed(true), DONE_VISIBLE_MS);
    return () => clearTimeout(timer);
  }, [ended]);

  const visible = active || (ended && !doneDismissed);
  const finalCountdown = active && shownSeconds <= FINAL_SECONDS;
  const scale = restFillScale(active, secondsLeft, totalSeconds);
  const clock = formatClock(shownSeconds);
  const fillTransition = active ? "transition-transform duration-1000 ease-linear" : "transition-none";

  return (
    <div className="pointer-events-none stick-bottom fixed inset-x-0 bottom-[max(0.75rem,env(safe-area-inset-bottom))] z-30 px-3 sm:px-6">
      <div
        inert={!visible}
        aria-hidden={!visible}
        data-testid="rest-timer-bar"
        className={cn(
          "relative mx-auto h-20 w-full max-w-[38rem] overflow-hidden rounded-[1.75rem] bg-secondary ring-1 transition-[translate,scale,opacity,box-shadow] motion-reduce:translate-y-0 motion-reduce:scale-100",
          visible
            ? "pointer-events-auto translate-y-0 scale-100 opacity-100 duration-500 ease-[cubic-bezier(0.34,1.4,0.64,1)]"
            : "translate-y-[calc(100%+1.5rem)] scale-95 opacity-0 duration-300 ease-in",
          finalCountdown || ended ? "ring-brand/70" : "ring-white/10"
        )}
      >
        <div
          aria-hidden="true"
          className={cn("absolute inset-0 origin-left bg-brand/15", fillTransition)}
          style={{ transform: `scaleX(${scale})` }}
        />
        <div
          aria-hidden="true"
          className={cn("absolute inset-x-0 bottom-0 h-1 origin-left bg-brand", fillTransition)}
          style={{ transform: `scaleX(${scale})` }}
        />

        {ended ? (
          <div className="relative flex h-full items-center justify-center bg-brand text-zinc-950 motion-safe:animate-[todo-fade-up_220ms_cubic-bezier(0.23,1,0.32,1)]">
            <p role="status" className="text-lg font-semibold">
              {shownNext === null ? t("Rest is over") : t("Go! Set {set}", { set: String(shownNext) })}
            </p>
          </div>
        ) : (
          <div className="relative flex h-full items-center gap-1.5 pl-5 pr-3">
            <div className="min-w-0 flex-1">
              <div
                role="timer"
                aria-label={`${t("Rest time")}: ${clock}`}
                className={cn(
                  "origin-left text-3xl font-semibold leading-none tabular-nums transition-[color,scale] duration-300",
                  finalCountdown ? "text-brand motion-safe:scale-110" : "text-foreground"
                )}
              >
                {clock.split("").map((char, idx) => (
                  <span
                    key={`${clock.length - idx}-${char}`}
                    aria-hidden="true"
                    className="inline-block motion-safe:animate-[todo-fade-up_240ms_cubic-bezier(0.23,1,0.32,1)]"
                  >
                    {char}
                  </span>
                ))}
              </div>
              <p className="mt-1.5 truncate text-xs text-muted-foreground">
                {shownNext === null ? t("Rest time") : t("Next: set {set}", { set: String(shownNext) })}
              </p>
            </div>
            <button
              type="button"
              onClick={() => onAdjust(-15)}
              disabled={shownSeconds <= 15}
              aria-label={t("15 seconds less rest")}
              className={roundButton}
            >
              -15
            </button>
            <button type="button" onClick={() => onAdjust(15)} aria-label={t("15 seconds more rest")} className={roundButton}>
              +15
            </button>
            <button
              type="button"
              onClick={onToggleSound}
              title={soundEnabled ? t("Sound on") : t("Sound off")}
              aria-label={soundEnabled ? t("Sound on") : t("Sound off")}
              className={roundButton}
            >
              {soundEnabled ? <Volume2 className="size-4" /> : <VolumeX className="size-4 text-muted-foreground" />}
            </button>
            <button
              type="button"
              onClick={onSkip}
              title={t("Skip")}
              aria-label={t("Skip")}
              className={cn(roundButton, "bg-brand text-zinc-950 hover:bg-brand-hover")}
            >
              <SkipForward className="size-4 fill-current" />
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
