"use client";

import type { DashboardLayout, DashboardMoneyModule } from "@backend/shared/dashboard";
import type { DashboardGlances } from "@backend/types/dashboard";
import { ArrowUpRight } from "lucide-react";
import type { CSSProperties, PointerEvent, ReactNode } from "react";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { ModuleBadge } from "@/components/module-icon";
import { moduleColor } from "@/lib/appearance-css";
import { t } from "@/lib/lang";
import { type AppModule, type ModuleId, moduleById } from "@/lib/modules";
import { cn } from "@/lib/utils";
import { ModuleLink } from "./module-link";
import { TileAddTask } from "./tile-add-task";
import { tileContent, Watermark } from "./tile-content";
import { ReopenButton, TileEditControls, VisibilityMenu } from "./tile-controls";
import { type PlacedTile, type TileSize, type Visibility, visibilityOf } from "./tile-layout";
import { useLivePulse } from "./use-live-pulse";
import { TodoTile } from "./todo-tile";
import { WorkoutTile } from "./workout-tile";

const SPANS: Record<TileSize, string> = {
  large: "col-span-2 row-span-2",
  wide: "col-span-2",
  small: "",
  compact: "",
};
const DESKTOP_COLUMNS = { 2: "lg:col-span-2", 4: "lg:col-span-4" };
const DESKTOP_ROWS = { 2: "lg:row-span-2", 3: "lg:row-span-3" };

export interface TileActions {
  onChanged: () => void;
  onVisibility: (id: DashboardMoneyModule, visibility: Visibility) => void;
  onResize: (id: ModuleId, size: TileSize | "reopen") => void;
  onStep: (id: ModuleId, step: -1 | 1) => void;
  onGrab: (event: PointerEvent<HTMLElement>, id: ModuleId) => void;
  onAddTask: (origin: SheetOrigin) => void;
}

/** The money module of a tile that has figures to hide. */
function moneyModule(id: ModuleId, glances: DashboardGlances): DashboardMoneyModule | null {
  if (id === "finance" && glances.finance?.totalCents != null) return id;
  return id === "cashflow" && glances.cashflow ? id : null;
}

function hasChart(id: ModuleId, glances: DashboardGlances): boolean {
  return id !== "finance" || (glances.finance?.history.length ?? 0) > 1;
}

/** One tile: a stretched link to the module with its live content on top. Buttons inside opt back into pointer events. */
export function ModuleTile({ tile, index, revision, glances, layout, editing, dragging, actions }: {
  tile: PlacedTile;
  index: number;
  /** Goes up with every full refresh, which lets the tasks start over. */
  revision: number;
  glances: DashboardGlances;
  layout: DashboardLayout;
  editing: boolean;
  dragging: boolean;
  actions: TileActions;
}) {
  const appModule = moduleById(tile.id);
  const title = t(appModule.title);
  const compact = tile.size === "compact";
  const pulse = useLivePulse(glances.pulse, tile.id === "pulse" && tile.size === "large");
  const money = moneyModule(tile.id, glances);
  const visibility = money ? visibilityOf(layout, money) : "all";
  const add = tile.id === "todo" ? <TileAddTask onAdd={actions.onAddTask} /> : null;
  const reopen = compact ? <ReopenButton title={title} onClick={() => actions.onResize(tile.id, "reopen")} /> : null;
  let button: ReactNode = reopen;
  if (money) button = <VisibilityMenu module={appModule} value={visibility} onChange={(next) => actions.onVisibility(money, next)} />;
  else if (add) button = <>{reopen}{add}</>;
  return (
    <article
      data-tile={tile.id}
      data-size={tile.size}
      data-dragging={dragging || undefined}
      onPointerDown={editing ? (event) => actions.onGrab(event, tile.id) : undefined}
      style={{ ...moduleColor(tile.id), "--index": index } as CSSProperties}
      className={cn(
        "dash-tile group squircle-card",
        SPANS[tile.size],
        tile.desktopColumns && DESKTOP_COLUMNS[tile.desktopColumns],
        tile.desktopRows && DESKTOP_ROWS[tile.desktopRows],
        editing && "cursor-grab select-none",
      )}
    >
      {!editing && (
        <ModuleLink
          module={appModule}
          label={t(appModule.external ? "dashboard.openExternal" : "dashboard.openModule", { module: title })}
          className="dash-link absolute inset-0 rounded-[inherit] outline-none"
        />
      )}
      <div
        inert={editing}
        className={cn(
          "pointer-events-none relative flex size-full flex-col transition-opacity duration-300",
          compact ? "justify-center px-3.5 lg:px-5" : "p-3.5 lg:p-5",
          editing && "opacity-55",
        )}
      >
        {compact ? (
          <TileHeader module={appModule} size="compact">{button}</TileHeader>
        ) : tile.id === "todo" && glances.todo ? (
          <TodoTile key={revision} todo={glances.todo} size={tile.size} header={<TileHeader module={appModule} size={tile.size} />} action={add} onChanged={actions.onChanged} />
        ) : tile.id === "workout" && glances.workout ? (
          <WorkoutTile workout={glances.workout} size={tile.size} header={(extra) => <TileHeader module={appModule} size={tile.size}>{extra}</TileHeader>} onChanged={actions.onChanged} />
        ) : (
          <TileBody module={appModule} size={tile.size} glances={tile.id === "pulse" ? { ...glances, pulse } : glances} chartOnly={visibility === "chart"}>
            {button}
          </TileBody>
        )}
      </div>
      {editing && (
        <TileEditControls
          tile={tile}
          title={title}
          onResize={(size) => actions.onResize(tile.id, size)}
          onStep={(step) => actions.onStep(tile.id, step)}
        />
      )}
    </article>
  );
}

function TileHeader({ module, size, children }: { module: AppModule; size: TileSize; children?: ReactNode }) {
  return (
    <header className={cn("flex items-center lg:gap-3", size === "small" || size === "compact" ? "gap-2" : "gap-2.5")}>
      <ModuleBadge id={module.id} size={size === "small" || size === "compact" ? "sm" : "md"} className="dash-badge" />
      <h2 className="min-w-0 flex-1 truncate text-[0.8125rem] font-semibold tracking-tight sm:text-sm lg:text-[0.9375rem]">{t(module.title)}</h2>
      {children}
      {!children && module.external && <ArrowUpRight className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />}
    </header>
  );
}

function TileBody({ module, size, glances, chartOnly, children }: {
  module: AppModule;
  size: TileSize;
  glances: DashboardGlances;
  chartOnly: boolean;
  children?: ReactNode;
}) {
  const content = tileContent(module.id, glances, { size });
  const header = <TileHeader module={module} size={size}>{children}</TileHeader>;
  if (chartOnly) {
    return (
      <>
        {header}
        <div className={cn("flex min-h-0 flex-1 items-center", size === "large" ? "mt-5" : "mt-3")}>
          {hasChart(module.id, glances) ? content?.visual : <p className="text-xs text-muted-foreground">{t("dashboard.visibility.noChart")}</p>}
        </div>
      </>
    );
  }
  const text = (
    <div className="min-w-0">
      {content?.value && (
        <div
          className={cn(
            "leading-tight font-medium tracking-tight tabular-nums",
            size === "small" ? "text-lg lg:text-2xl" : size === "wide" ? "text-2xl lg:text-[1.75rem]" : "text-3xl lg:text-4xl",
          )}
        >
          {content.value}
        </div>
      )}
      <p className="mt-1 line-clamp-2 text-xs leading-snug text-muted-foreground lg:text-[0.8125rem]">{content ? content.caption : t(module.subtitle)}</p>
    </div>
  );

  if (size === "small" || !content?.visual) {
    return (
      <>
        {header}
        {moneyModule(module.id, glances) && hasChart(module.id, glances) && <div className="mt-2.5 mb-1.5 min-h-0 flex-1">{content?.visual}</div>}
        <div className="mt-auto flex items-end justify-between gap-2">
          {text}
          {size === "small" && content?.mini}
        </div>
        {!content?.visual && !content?.mini && <Watermark id={module.id} large={size === "large"} />}
      </>
    );
  }
  if (size === "wide") {
    return (
      <div className="grid h-full min-h-0 grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)] gap-3 lg:grid-cols-2 lg:gap-4">
        <div className="flex min-w-0 flex-col justify-between">
          {header}
          {text}
        </div>
        <div className="flex min-h-0 min-w-0 items-center">{content.visual}</div>
      </div>
    );
  }
  return (
    <>
      {header}
      <div className="my-5 flex min-h-0 flex-1 items-center">{content.visual}</div>
      {text}
    </>
  );
}
