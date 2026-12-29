"use client";

import React, { useState, useEffect, useRef } from "react";
import { Play, Pause, RotateCcw, Check, X, Plus, Minus, Target, Volume2, VolumeX, ChevronsRight } from "lucide-react";
import { Button } from "@/components/ui/button";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";
import { pauseAccumulate, restoreSetTimer, saveSetTimerSnapshot, type SetTimerSnapshot } from "@/app/workouts/session/set-timer";
import {
  triggerSetTimerCompletion,
  scheduleSetEndSound,
  cancelScheduledSound,
  resetTimerTriggerState,
  unlockAudio,
  requestNotificationPermission,
  isSoundEnabled,
  setSoundEnabled,
  clearActiveNotifications,
  playLoudBeep,
  requestScreenWakeLock,
  releaseScreenWakeLock,
} from "@/app/workouts/session/sound";
import { formatClock } from "@/app/workouts/duration";

interface RepTimerModalProps {
  sessionId?: number;
  exIdx?: number;
  setIdx?: number;
  restored?: SetTimerSnapshot | null;
  exerciseName: string;
  setNumber: number;
  targetDurationSeconds?: number | null;
  perSide?: boolean;
  onFinish: (elapsedSeconds: number) => void;
  onClose: () => void;
}


export function RepTimerModal({
  sessionId,
  exIdx = 0,
  setIdx = 0,
  restored = null,
  exerciseName,
  setNumber,
  targetDurationSeconds,
  perSide = false,
  onFinish,
  onClose,
}: RepTimerModalProps) {
  const initialTarget = targetDurationSeconds && targetDurationSeconds > 0 ? targetDurationSeconds : 30;

  const [initialRestore] = useState(() => (restored ? restoreSetTimer(restored, Date.now()) : null));
  const [targetTime, setTargetTime] = useState<number>(restored?.targetTime ?? initialTarget);
  const [isRunning, setIsRunning] = useState(initialRestore ? initialRestore.isRunning : true);
  const [elapsedMs, setElapsedMs] = useState(initialRestore?.elapsedMs ?? 0);
  const [side, setSide] = useState<1 | 2>(1);
  const [doneSides, setDoneSides] = useState<number[]>([]);
  const [soundEnabled, setSoundEnabledState] = useState(() => isSoundEnabled());

  const startTimeRef = useRef<number | null>(initialRestore?.runStartMs ?? null);
  const accumulatedMsRef = useRef<number>(initialRestore?.accumulatedMs ?? 0);
  const animFrameRef = useRef<number | null>(null);
  
  const last3BeepSecRef = useRef<number | null>(null);
  const targetChimeTriggeredRef = useRef(
    Boolean(initialRestore && targetDurationSeconds && targetDurationSeconds > 0 && initialRestore.elapsedMs / 1000 >= (restored?.targetTime ?? 0))
  );

  const persist = () => {
    if (sessionId === undefined) return;
    saveSetTimerSnapshot({
      sessionId,
      exIdx,
      setIdx,
      exerciseName,
      setNumber,
      targetDurationSeconds: targetDurationSeconds ?? null,
      targetTime,
      accumulatedMs: accumulatedMsRef.current,
      runStartMs: startTimeRef.current,
    });
  };

  function toggleSound() {
    const next = !soundEnabled;
    setSoundEnabledState(next);
    setSoundEnabled(next);
    if (isRunning && targetDurationSeconds && targetDurationSeconds > 0 && !targetChimeTriggeredRef.current) {
      const currentElapsedSec = Math.floor(pauseAccumulate(accumulatedMsRef.current, startTimeRef.current, Date.now()) / 1000);
      const remainingSecs = targetTime - currentElapsedSec;
      if (remainingSecs > 0) {
        scheduleSetEndSound(remainingSecs, exerciseName, setNumber);
      }
    }
  }

  useEffect(() => {
    unlockAudio();
    requestNotificationPermission();
  }, []);

  useEffect(() => {
    if (isRunning) {
      requestScreenWakeLock();
    } else {
      releaseScreenWakeLock();
    }
    return () => {
      releaseScreenWakeLock();
    };
  }, [isRunning]);

  // Schedule background sound & vibration notification whenever running state or target changes
  useEffect(() => {
    if (isRunning && targetDurationSeconds && targetDurationSeconds > 0 && !targetChimeTriggeredRef.current) {
      const currentElapsedSec = Math.floor(pauseAccumulate(accumulatedMsRef.current, startTimeRef.current, Date.now()) / 1000);
      const remainingSecs = targetTime - currentElapsedSec;
      if (remainingSecs > 0) {
        scheduleSetEndSound(remainingSecs, exerciseName, setNumber);
      }
    } else if (!isRunning) {
      cancelScheduledSound();
    }
  }, [isRunning, targetTime, targetDurationSeconds, exerciseName, setNumber, soundEnabled, side]);


  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.visibilityState === "visible") {
        if (isRunning) {
          requestScreenWakeLock();
        }
        if (isRunning && startTimeRef.current !== null) {
          const now = Date.now();
          const currentTotalMs = accumulatedMsRef.current + (now - startTimeRef.current);
          setElapsedMs(currentTotalMs);

          const currentElapsedSec = Math.floor(currentTotalMs / 1000);
          if (targetDurationSeconds && targetDurationSeconds > 0) {
            const secsRemaining = targetTime - currentElapsedSec;
            if (secsRemaining <= 0 && !targetChimeTriggeredRef.current) {
              targetChimeTriggeredRef.current = true;
              const skipSound = secsRemaining < -2;
              triggerSetTimerCompletion(exerciseName, setNumber, skipSound);
            }
          }
        }
      }
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
    };
  }, [isRunning, targetTime, targetDurationSeconds, exerciseName, setNumber]);

  useEffect(() => {
    if (isRunning) {
      if (startTimeRef.current === null) startTimeRef.current = Date.now();

      const updateLoop = () => {
        if (startTimeRef.current !== null) {
          const now = Date.now();
          const currentTotalMs = accumulatedMsRef.current + (now - startTimeRef.current);
          setElapsedMs(currentTotalMs);

          const currentElapsedSec = Math.floor(currentTotalMs / 1000);

          if (targetDurationSeconds && targetDurationSeconds > 0) {
            const secsRemaining = targetTime - currentElapsedSec;
            if (secsRemaining <= 3 && secsRemaining > 0 && last3BeepSecRef.current !== secsRemaining) {
              last3BeepSecRef.current = secsRemaining;
              playLoudBeep();
            }

            if (secsRemaining <= 0 && !targetChimeTriggeredRef.current) {
              targetChimeTriggeredRef.current = true;
              triggerSetTimerCompletion(exerciseName, setNumber);
            }
          }

          animFrameRef.current = requestAnimationFrame(updateLoop);
        }
      };

      animFrameRef.current = requestAnimationFrame(updateLoop);
    } else {
      if (startTimeRef.current !== null) {
        accumulatedMsRef.current = pauseAccumulate(accumulatedMsRef.current, startTimeRef.current, Date.now());
        startTimeRef.current = null;
        setElapsedMs(accumulatedMsRef.current);
      }
      if (animFrameRef.current !== null) {
        cancelAnimationFrame(animFrameRef.current);
      }
    }

    return () => {
      if (animFrameRef.current !== null) {
        cancelAnimationFrame(animFrameRef.current);
      }
    };
  }, [isRunning, targetTime, targetDurationSeconds, exerciseName, setNumber, side]);

  useEffect(() => {
    persist();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isRunning, targetTime]);

  useEffect(() => {
    return () => {
      cancelScheduledSound();
      clearActiveNotifications();
    };
  }, []);

  const elapsedSeconds = Math.floor(elapsedMs / 1000);
  const isCountdown = targetDurationSeconds != null && targetDurationSeconds > 0;
  const targetExpired = isCountdown && elapsedSeconds >= targetTime;
  const toNextSide = perSide && side === 1;
  const displaySeconds = isCountdown ? targetTime - elapsedSeconds : elapsedSeconds;

  const totalTargetMs = targetTime * 1000;
  const progressPercent = isCountdown
    ? Math.min(100, Math.max(0, (elapsedMs / totalTargetMs) * 100))
    : Math.min(100, (elapsedMs % 60000) / 600);

  const handleTogglePlay = () => {
    unlockAudio();
    setIsRunning((prev) => !prev);
  };

  const handleReset = () => {
    cancelScheduledSound();
    clearActiveNotifications();
    resetTimerTriggerState();
    setIsRunning(false);
    startTimeRef.current = null;
    accumulatedMsRef.current = 0;
    setElapsedMs(0);
    last3BeepSecRef.current = null;
    targetChimeTriggeredRef.current = false;
    persist();
  };

  const handleAdjustTime = (delta: number) => {
    if (isCountdown) {
      setTargetTime((prev) => Math.max(5, prev + delta));
    } else {
      const now = Date.now();
      accumulatedMsRef.current = Math.max(0, pauseAccumulate(accumulatedMsRef.current, startTimeRef.current, now) + delta * 1000);
      if (startTimeRef.current !== null) startTimeRef.current = now;
      setElapsedMs(accumulatedMsRef.current);
      persist();
    }
  };

  const restartForSide = (nextSide: 1 | 2) => {
    clearActiveNotifications();
    cancelScheduledSound();
    resetTimerTriggerState();
    accumulatedMsRef.current = 0;
    startTimeRef.current = null;
    last3BeepSecRef.current = null;
    targetChimeTriggeredRef.current = false;
    setElapsedMs(0);
    setIsRunning(true);
    setSide(nextSide);
  };

  const handleCompleteWithSeconds = (secs: number) => {
    clearActiveNotifications();
    if (toNextSide) {
      setDoneSides((prev) => (prev.includes(side) ? prev : [...prev, side]));
      restartForSide(2);
      return;
    }
    onFinish(Math.max(1, secs));
  };

  const primarySeconds = targetExpired ? targetTime : elapsedSeconds;
  const secondarySeconds = targetExpired ? elapsedSeconds : targetTime;
  const showSecondary = isCountdown && primarySeconds !== secondarySeconds;
  const saveIcon = (isTarget: boolean) =>
    isTarget ? <Target className="size-5 shrink-0" /> : <Check className="size-5 shrink-0 stroke-[2.5px]" />;
  const saveLabel = (secs: number) => `${toNextSide ? t("Next side") : t("Save")} (${formatClock(secs)})`;
  const iconBtn =
    "min-h-11 min-w-11 inline-flex items-center justify-center rounded-full text-zinc-400 hover:text-white hover:bg-white/10 transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50";

  return (
    <ModalOverlay
      open
      onClose={onClose}
      label={`${exerciseName} — ${t("Set")} ${setNumber}`}
    >
      <div className="relative w-full max-w-md bg-popover ring-1 ring-foreground/10 rounded-3xl p-4 sm:p-6 flex flex-col items-center gap-5 text-zinc-100">
        <div className="w-full flex items-center gap-1">
          <div className="min-w-0 flex-1 pl-1">
            <h3 className="font-semibold text-base text-foreground leading-tight truncate">{exerciseName}</h3>
            <p className="text-xs text-muted-foreground">{t("Set")} {setNumber}</p>
          </div>
          <button type="button" onClick={handleReset} className={iconBtn} title={t("Reset")} aria-label={t("Reset")}>
            <RotateCcw className="size-5" />
          </button>
          <button
            type="button"
            onClick={toggleSound}
            className={iconBtn}
            title={soundEnabled ? t("Sound on") : t("Sound off")}
            aria-label={soundEnabled ? t("Sound on") : t("Sound off")}
          >
            {soundEnabled ? <Volume2 className="size-5 text-brand" /> : <VolumeX className="size-5" />}
          </button>
          <button type="button" onClick={onClose} className={iconBtn} aria-label={t("Sluiten")}>
            <X className="size-5" />
          </button>
        </div>

        {perSide && (
          <div role="group" aria-label={t("Side")} className="flex w-40 rounded-full bg-white/[0.06] p-1">
            {([1, 2] as const).map((n) => (
              <button
                key={n}
                type="button"
                aria-pressed={side === n}
                onClick={() => side !== n && restartForSide(n)}
                className={`min-h-11 flex-1 inline-flex items-center justify-center gap-1 rounded-full text-sm font-semibold tabular-nums transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50 ${
                  doneSides.includes(n) ? "text-brand" : side === n ? "text-white" : "text-zinc-500 hover:text-zinc-300"
                } ${side === n ? "bg-white/15" : ""}`}
              >
                {doneSides.includes(n) ? <Check className="size-4 stroke-[3px]" /> : null}
                {n}
              </button>
            ))}
          </div>
        )}

        <div className="relative size-56 sm:size-60 flex items-center justify-center">
          <svg className="size-full -rotate-90" viewBox="0 0 100 100" aria-hidden="true">
            <circle cx="50" cy="50" r="44" className="stroke-zinc-800" strokeWidth="5" fill="transparent" />
            <circle
              cx="50"
              cy="50"
              r="44"
              className="stroke-brand"
              strokeWidth="5"
              strokeDasharray={276.46}
              strokeDashoffset={276.46 - (276.46 * progressPercent) / 100}
              strokeLinecap="round"
              fill="transparent"
            />
          </svg>
          <button
            type="button"
            onClick={handleTogglePlay}
            aria-label={isRunning ? t("Pause") : t("Resume")}
            className="absolute inset-6 rounded-full flex flex-col items-center justify-center gap-1 outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            <span
              className={`text-6xl font-bold tracking-tight tabular-nums ${
                targetExpired ? "text-brand" : "text-white"
              } ${isRunning ? "" : "opacity-60"}`}
            >
              {formatClock(displaySeconds)}
            </span>
            {isRunning ? <Pause className="size-5 text-zinc-500 fill-current" /> : <Play className="size-5 text-zinc-300 fill-current" />}
          </button>
        </div>

        <div className="flex items-center gap-3">
          <Button
            variant="outline"
            onClick={() => handleAdjustTime(-10)}
            aria-label="-10s"
            className="min-h-11 min-w-20 rounded-full border-white/10 bg-white/5 hover:bg-white/10 text-sm gap-1"
          >
            <Minus className="size-3.5" /> 10s
          </Button>
          <Button
            variant="outline"
            onClick={() => handleAdjustTime(10)}
            aria-label="+10s"
            className="min-h-11 min-w-20 rounded-full border-white/10 bg-white/5 hover:bg-white/10 text-sm gap-1"
          >
            <Plus className="size-3.5" /> 10s
          </Button>
        </div>

        <div className="w-full flex items-stretch gap-2">
          <Button
            onClick={() => handleCompleteWithSeconds(primarySeconds)}
            aria-label={saveLabel(primarySeconds)}
            className="flex-1 basis-0 min-w-0 bg-brand text-black font-semibold hover:bg-brand/90 min-h-14 rounded-2xl text-lg gap-2 px-3 tabular-nums"
          >
            {saveIcon(targetExpired)}
            <span>{formatClock(primarySeconds)}</span>
            {toNextSide && <ChevronsRight className="size-5 shrink-0" />}
          </Button>
          {showSecondary && (
            <Button
              variant="outline"
              onClick={() => handleCompleteWithSeconds(secondarySeconds)}
              aria-label={saveLabel(secondarySeconds)}
              className="flex-1 basis-0 min-w-0 border-white/10 bg-white/5 text-zinc-300 hover:bg-white/10 min-h-14 rounded-2xl text-lg gap-2 px-3 tabular-nums"
            >
              {saveIcon(!targetExpired)}
              <span>{formatClock(secondarySeconds)}</span>
              {toNextSide && <ChevronsRight className="size-5 shrink-0" />}
            </Button>
          )}
        </div>
      </div>
    </ModalOverlay>
  );
}
