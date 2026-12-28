"use client";

import type { DashboardGlances } from "@backend/types/dashboard";
import Image from "next/image";
import { type PointerEvent, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { RunningWorkoutCard } from "@/app/workouts/running-workout-card";
import { ImpersonationBanner } from "@/components/impersonation-banner";
import { UserMenu } from "@/components/user-menu";
import { api, type AuthUser } from "@/lib/api";
import { t } from "@/lib/lang";
import { canOpen, MODULES } from "@/lib/modules";
import { rememberHideAmounts } from "./amounts-cookie";
import { CommandMenu } from "./command-menu";
import { CoverMenu } from "./cover-menu";
import { NO_COVER_IMAGE } from "./cover-settings";
import { ModuleTile } from "./module-tile";
import { SignalLinks } from "./signal-links";
import { signalsFrom } from "./signals";
import { layoutTiles } from "./tile-layout";
import { useCover } from "./use-cover";

/** Keeps the shown tasks (so a checked one can be undone) while everything around them updates. */
function keepTasks(current: DashboardGlances, next: DashboardGlances): DashboardGlances {
  if (!current.todo || !next.todo) return next;
  return { ...next, todo: { ...next.todo, open: current.todo.open, tasks: current.todo.tasks } };
}

export function DashboardClient({ user, initialGlances, greeting, date, initialHideAmounts }: {
  user: AuthUser;
  initialGlances: DashboardGlances;
  greeting: string;
  date: string;
  initialHideAmounts: boolean;
}) {
  const { username, modules: userModules, isImpersonated, impersonatedBy } = user;
  const [glances, setGlances] = useState(initialGlances);
  const [revision, setRevision] = useState(0);
  const [hideAmounts, setHideAmounts] = useState(initialHideAmounts);
  const { cover, update: updateCover, saved: coverSaved } = useCover(username);
  const grid = useRef<HTMLElement>(null);
  const latestRequest = useRef(0);

  const tiles = useMemo(
    () => layoutTiles(MODULES.filter((module) => canOpen(module, userModules)).map((module) => module.id)),
    [userModules],
  );
  const signals = signalsFrom(glances);
  const activeWorkout = glances.workout?.active;

  const refresh = useCallback(async (merge?: typeof keepTasks) => {
    const request = ++latestRequest.current;
    try {
      const next = await api.dashboard.glances();
      if (request !== latestRequest.current) return;
      setGlances((current) => (merge ? merge(current, next) : next));
      if (!merge) setRevision((current) => current + 1);
    } catch (error) {
      console.error("Could not refresh the dashboard", error);
    }
  }, []);

  useEffect(() => {
    const onVisible = () => {
      if (document.visibilityState === "visible") void refresh();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [refresh]);

  const toggleAmounts = () => {
    rememberHideAmounts(!hideAmounts);
    setHideAmounts(!hideAmounts);
  };

  const trackPointer = (event: PointerEvent) => {
    if (event.pointerType !== "mouse" || !grid.current) return;
    for (const tile of grid.current.querySelectorAll<HTMLElement>("[data-tile]")) {
      const rect = tile.getBoundingClientRect();
      tile.style.setProperty("--mx", `${event.clientX - rect.left}px`);
      tile.style.setProperty("--my", `${event.clientY - rect.top}px`);
    }
  };

  return (
    <div className="relative min-h-screen w-full overflow-x-clip bg-black text-foreground">
      {isImpersonated && impersonatedBy && <ImpersonationBanner username={username} impersonatedBy={impersonatedBy} />}

      <div aria-hidden="true" className="absolute inset-x-0 top-0 h-[27rem] overflow-hidden sm:h-[30rem]">
        {cover && cover.image !== NO_COVER_IMAGE && (
          <div
            className="absolute inset-0 bg-cover bg-[center_38%] duration-1000 animate-in fade-in"
            style={{
              backgroundImage: `url(${JSON.stringify(cover.image)})`,
              filter: `blur(${cover.blur}px) brightness(${cover.brightness}%)`,
              transform: cover.blur > 0 ? "scale(1.12)" : undefined,
            }}
          />
        )}
        <div className="absolute inset-0 bg-linear-to-r from-black/55 to-transparent to-70%" />
        <div className="absolute inset-0 bg-linear-to-b from-black/45 via-black/35 via-40% to-black to-95%" />
      </div>

      <div className="relative mx-auto flex w-full max-w-[82rem] flex-col px-4 pb-12 sm:px-6 lg:px-10">
        <header className="relative z-20 flex h-20 items-center justify-between">
          <span className="flex items-center gap-2 text-base font-semibold tracking-tight">
            <Image src="/logo.svg" alt="" width={48} height={18} priority />
            S-Base
          </span>
          <div className="flex items-center gap-2">
            {tiles.length > 0 && <CommandMenu userModules={userModules} />}
            {cover && <CoverMenu cover={cover} saved={coverSaved} onChange={updateCover} />}
            <UserMenu user={user} />
          </div>
        </header>

        <main id="main-content">
          <section className="flex min-h-40 flex-col justify-end pb-6 sm:min-h-52 sm:pb-8">
            <p className="text-sm font-medium text-zinc-200">{date}</p>
            <h1 className="mt-1.5 mb-4 font-display text-[clamp(2.125rem,5.5vw,3.75rem)] leading-[1.05] font-medium tracking-tight text-balance wrap-break-word">
              {greeting}
            </h1>
            {signals.length > 0 ? (
              <SignalLinks signals={signals} />
            ) : (
              tiles.length > 0 && <p className="flex min-h-10 items-center text-sm text-zinc-200">{t("dashboard.signal.none")}</p>
            )}
          </section>

          {activeWorkout && (
            <div className="mb-3 lg:mb-4">
              <RunningWorkoutCard session={activeWorkout} compact />
            </div>
          )}

          {tiles.length === 0 ? (
            <p className="squircle-card bg-card p-6 text-sm text-muted-foreground">{t("dashboard.noModules")}</p>
          ) : (
            <section
              ref={grid}
              aria-label={t("dashboard.modules")}
              onPointerMove={trackPointer}
              className="dash-grid grid auto-rows-[9.5rem] grid-cols-2 gap-3 lg:auto-rows-[11rem] lg:grid-cols-4 lg:gap-4"
            >
              {tiles.map((tile, index) => (
                <ModuleTile
                  key={tile.id === "todo" ? `todo-${revision}` : tile.id}
                  tile={tile}
                  index={index}
                  glances={glances}
                  hideAmounts={hideAmounts}
                  onToggleAmounts={toggleAmounts}
                  onChanged={() => void refresh(keepTasks)}
                />
              ))}
            </section>
          )}
        </main>
      </div>
    </div>
  );
}
