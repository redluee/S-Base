"use client";

import type { DashboardLayout } from "@backend/shared/dashboard";
import type { DashboardGlances } from "@backend/types/dashboard";
import { LayoutDashboard } from "lucide-react";
import { type CSSProperties, type PointerEvent, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { RunningWorkoutCard } from "@/app/workouts/running-workout-card";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { ImpersonationBanner } from "@/components/impersonation-banner";
import { Logo } from "@/components/logo";
import { UserMenu } from "@/components/user-menu";
import { InlineAlert } from "@/components/ui/inline-alert";
import { api, type AuthUser } from "@/lib/api";
import { t } from "@/lib/lang";
import { canOpen, moduleById, MODULES, type ModuleId } from "@/lib/modules";
import { cn } from "@/lib/utils";
import { CommandMenu } from "./command-menu";
import { CoverMenu } from "./cover-menu";
import { CoverPhoto } from "./cover-photo";
import { DashboardQuickAdd } from "./dashboard-quick-add";
import { NO_COVER_IMAGE } from "./cover-settings";
import { headerControl } from "./header-control";
import { ModuleTile, type TileActions } from "./module-tile";
import { SignalLinks } from "./signal-links";
import { signalsFrom } from "./signals";
import { EditBar } from "./tile-controls";
import { arrangeTiles, moveTile, neighbour, reopenTile, resetTiles, resizeTile, setVisibility } from "./tile-layout";
import { useCover } from "./use-cover";
import { useTileLayout } from "./use-tile-layout";
import { useTileMotion } from "./use-tile-motion";
import { useServerState } from "@/lib/use-server-state";

/** Longer than the whole entrance, charts included. */
const ENTRANCE_MS = 2000;

/** Keeps the shown tasks (so a checked one can be undone) while everything around them updates. */
function keepTasks(current: DashboardGlances, next: DashboardGlances): DashboardGlances {
  if (!current.todo || !next.todo) return next;
  return { ...next, todo: { ...next.todo, open: current.todo.open, tasks: current.todo.tasks } };
}

export function DashboardClient({ user, initialGlances, greeting, date, initialLayout }: {
  user: AuthUser;
  initialGlances: DashboardGlances;
  greeting: string;
  date: string;
  initialLayout: DashboardLayout;
}) {
  const { username, modules: userModules, isImpersonated, impersonatedBy } = user;
  const [checkedOff, setCheckedOff] = useState(false);
  const [glances, setGlances] = useServerState(initialGlances, checkedOff ? keepTasks : undefined);
  const [revision, setRevision] = useState(0);
  const [editing, setEditing] = useState(false);
  const [announcement, setAnnouncement] = useState("");
  const { layout, change, error: layoutError } = useTileLayout(initialLayout);
  const { cover, update: updateCover, saved: coverSaved } = useCover(username);
  const [addOrigin, setAddOrigin] = useState<SheetOrigin | "instant" | null>(null);
  const latestRequest = useRef(0);
  const [settled, setSettled] = useState(false);

  const { tiles, mobileRows, desktopRows } = useMemo(
    () => arrangeTiles(MODULES.filter((module) => canOpen(module, userModules)).map((module) => module.id), layout),
    [userModules, layout],
  );
  const { grid, capture, grab, draggedId } = useTileMotion(tiles, (id, target) => update(moveTile(layout, tiles, id, target)));
  const signals = signalsFrom(glances);
  const activeWorkout = glances.workout?.active;
  // Whatever lies on the photo keeps the dark look in both themes; without a photo the header follows the theme.
  const onPhoto = cover?.image !== NO_COVER_IMAGE;
  const headerTheme = onPhoto ? "dark" : undefined;

  const refresh = useCallback(async (merge?: typeof keepTasks) => {
    const request = ++latestRequest.current;
    try {
      const next = await api.dashboard.glances();
      if (request !== latestRequest.current) return;
      setGlances((current) => (merge ? merge(current, next) : next));
      if (merge) return;
      setRevision((current) => current + 1);
      setCheckedOff(false);
    } catch (error) {
      console.error("Could not refresh the dashboard", error);
    }
  }, [setGlances]);

  const closeAdd = useCallback(() => setAddOrigin(null), []);
  const showAdded = useCallback(() => void refresh((_, next) => next), [refresh]);

  // A tile that moves in the page would otherwise play its entrance again.
  useEffect(() => {
    const timeout = window.setTimeout(() => setSettled(true), ENTRANCE_MS);
    return () => window.clearTimeout(timeout);
  }, []);

  useEffect(() => {
    const onVisible = () => {
      if (document.visibilityState === "visible") void refresh();
    };
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [refresh]);

  useEffect(() => {
    if (!editing) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") setEditing(false);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [editing]);

  function update(next: DashboardLayout) {
    capture();
    change(next);
  }

  const step = (id: ModuleId, direction: -1 | 1) => {
    const target = neighbour(tiles, id, direction);
    if (!target) return;
    const next = moveTile(layout, tiles, id, target);
    update(next);
    setAnnouncement(
      t("dashboard.layout.moved", {
        module: t(moduleById(id).title),
        position: String(next.order.indexOf(id) + 1),
        total: String(tiles.length),
      }),
    );
  };

  const actions: TileActions = {
    onChanged: () => {
      setCheckedOff(true);
      void refresh(keepTasks);
    },
    onVisibility: (id, visibility) => update(setVisibility(layout, id, visibility)),
    onResize: (id, size) => update(size === "reopen" ? reopenTile(layout, id) : resizeTile(layout, id, size)),
    onStep: step,
    onGrab: grab,
    onAddTask: setAddOrigin,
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
    <div className={cn("dash-page relative min-h-screen w-full overflow-x-clip bg-black text-foreground", settled && "dash-settled")}>
      {isImpersonated && impersonatedBy && <ImpersonationBanner username={username} impersonatedBy={impersonatedBy} />}

      <div aria-hidden="true" className="absolute inset-x-0 top-0 h-[27rem] overflow-hidden sm:h-[30rem]">
        <div data-theme={headerTheme} className={cn("absolute inset-0", onPhoto && "bg-black")}>
          {cover && onPhoto && <CoverPhoto cover={cover} />}
          <div className="absolute inset-0 bg-linear-to-r from-black/55 to-transparent to-70%" />
          <div className={cn("absolute inset-0 bg-linear-to-b from-black/45 via-black/35 via-40% to-black to-95%", onPhoto && "light:via-black/50 light:to-black/35")} />
          <div className="dash-grain absolute inset-0" />
        </div>
        {onPhoto && <div className="absolute inset-x-0 bottom-0 hidden h-36 bg-linear-to-b from-transparent to-black light:block" />}
      </div>

      <div className={cn("relative mx-auto flex w-full max-w-[82rem] flex-col px-4 sm:px-6 lg:px-10", editing ? "pb-28" : "pb-12")}>
        <header data-theme={headerTheme} style={{ "--order": 0 } as CSSProperties} className="dash-enter relative z-20 flex h-20 items-center justify-between text-foreground">
          <span className="flex items-center gap-2 text-base font-semibold tracking-tight">
            <Logo width={48} />
            <span className="max-[22rem]:sr-only">S-Base</span>
          </span>
          <div className="flex items-center gap-2">
            {tiles.length > 0 && <CommandMenu userModules={userModules} />}
            {tiles.length > 0 && (
              <button
                type="button"
                onClick={() => setEditing(!editing)}
                aria-pressed={editing}
                aria-label={t("dashboard.layout.edit")}
                className={cn(headerControl, "w-11 justify-center", editing && "border-brand text-brand hover:text-brand")}
              >
                <LayoutDashboard className="size-4.5" aria-hidden="true" />
              </button>
            )}
            {cover ? <CoverMenu cover={cover} saved={coverSaved} onChange={updateCover} /> : <span aria-hidden="true" className="w-11" />}
            <UserMenu user={user} />
          </div>
        </header>

        <main id="main-content">
          <section data-theme={headerTheme} className="flex min-h-40 flex-col justify-end pb-6 text-foreground sm:min-h-52 sm:pb-8">
            <p style={{ "--order": 0 } as CSSProperties} className="dash-enter text-sm font-medium text-zinc-200">{date}</p>
            <h1 style={{ "--order": 1 } as CSSProperties} className="dash-enter mt-1.5 mb-4 font-display text-[clamp(2.125rem,5.5vw,3.75rem)] leading-[1.05] font-medium tracking-tight text-balance wrap-break-word">
              {greeting}
            </h1>
            {signals.length > 0 && (
              <div style={{ "--order": 2 } as CSSProperties} className="dash-enter">
                <SignalLinks signals={signals} />
              </div>
            )}
          </section>

          {activeWorkout && (
            <div className="mb-3 lg:mb-4">
              <RunningWorkoutCard session={activeWorkout} compact />
            </div>
          )}

          {layoutError && <InlineAlert className="mb-3">{layoutError}</InlineAlert>}
          {tiles.length === 0 ? (
            <p className="squircle-card bg-card p-6 text-sm text-muted-foreground">{t("dashboard.noModules")}</p>
          ) : (
            <section
              ref={grid}
              aria-label={t("dashboard.modules")}
              onPointerMove={trackPointer}
              style={{ "--mobile-rows": mobileRows, "--desktop-rows": desktopRows } as CSSProperties}
              className="dash-grid relative grid grid-flow-dense grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-4"
            >
              {tiles.map((tile, index) => (
                <ModuleTile
                  key={tile.id}
                  revision={revision}
                  tile={tile}
                  index={index}
                  glances={glances}
                  layout={layout}
                  editing={editing}
                  dragging={tile.id === draggedId}
                  actions={actions}
                />
              ))}
            </section>
          )}
          <p role="status" className="sr-only">{announcement}</p>
        </main>
      </div>
      {canOpen(moduleById("todo"), userModules) && (
        <DashboardQuickAdd userId={user.id} origin={addOrigin} onOpen={setAddOrigin} onClose={closeAdd} onAdded={showAdded} />
      )}
      {editing && <EditBar onReset={() => update(resetTiles(layout))} onDone={() => setEditing(false)} />}
    </div>
  );
}
