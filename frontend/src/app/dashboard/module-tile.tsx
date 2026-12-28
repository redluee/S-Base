"use client";

import type { DashboardGlances } from "@backend/types/dashboard";
import { ArrowUpRight, Eye, EyeOff } from "lucide-react";
import type { CSSProperties, ReactNode } from "react";
import { ModuleBadge } from "@/components/module-icon";
import { t } from "@/lib/lang";
import { type AppModule, moduleById } from "@/lib/modules";
import { cn } from "@/lib/utils";
import { ModuleLink } from "./module-link";
import { tileContent, Watermark } from "./tile-content";
import type { PlacedTile, TileSize } from "./tile-layout";
import { TodoTile } from "./todo-tile";

const SPANS: Record<TileSize, string> = {
  full: "col-span-2 row-span-2 lg:col-span-4",
  hero: "col-span-2 row-span-2",
  wide: "col-span-2",
  small: "",
};

/** One tile: a stretched link to the module with its live content on top. Buttons inside opt back into pointer events. */
export function ModuleTile({ tile, index, glances, hideAmounts, onToggleAmounts, onChanged }: {
  tile: PlacedTile;
  index: number;
  glances: DashboardGlances;
  hideAmounts: boolean;
  onToggleAmounts: () => void;
  onChanged: () => void;
}) {
  const appModule = moduleById(tile.id);
  const showsAmounts = tile.id === "finance" ? glances.finance?.totalCents != null : tile.id === "cashflow" && Boolean(glances.cashflow);
  return (
    <article
      data-tile={tile.id}
      style={{ "--module-color": appModule.accentColor, "--index": index } as CSSProperties}
      className={cn("dash-tile group squircle-card", SPANS[tile.size])}
    >
      <ModuleLink
        module={appModule}
        label={t(appModule.external ? "dashboard.openExternal" : "dashboard.openModule", { module: t(appModule.title) })}
        className="dash-link absolute inset-0 rounded-[inherit] outline-none"
      />
      <div className="pointer-events-none relative flex size-full flex-col p-3.5 lg:p-5">
        {tile.id === "todo" && glances.todo ? (
          <TodoTile todo={glances.todo} header={<TileHeader module={appModule} size={tile.size} />} onChanged={onChanged} />
        ) : (
          <TileBody module={appModule} size={tile.size} glances={glances} hideAmounts={hideAmounts}>
            {showsAmounts && <AmountToggle hidden={hideAmounts} onToggle={onToggleAmounts} />}
          </TileBody>
        )}
      </div>
    </article>
  );
}

function AmountToggle({ hidden, onToggle }: { hidden: boolean; onToggle: () => void }) {
  const Icon = hidden ? EyeOff : Eye;
  return (
    <button
      type="button"
      onClick={onToggle}
      aria-label={t(hidden ? "dashboard.amounts.show" : "dashboard.amounts.hide")}
      className="pointer-events-auto -m-3 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-(--module-color) lg:-m-2"
    >
      <Icon className="size-4" aria-hidden="true" />
    </button>
  );
}

function TileHeader({ module, size, children }: { module: AppModule; size: TileSize; children?: ReactNode }) {
  return (
    <header className={cn("flex items-center lg:gap-3", size === "small" ? "gap-2" : "gap-2.5")}>
      <ModuleBadge id={module.id} size={size === "small" ? "sm" : "md"} className="dash-badge" />
      <h2 className="min-w-0 flex-1 truncate text-[0.8125rem] font-semibold tracking-tight sm:text-sm lg:text-[0.9375rem]">{t(module.title)}</h2>
      {children}
      {!children && module.external && <ArrowUpRight className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />}
    </header>
  );
}

function TileBody({ module, size, glances, hideAmounts, children }: {
  module: AppModule;
  size: TileSize;
  glances: DashboardGlances;
  hideAmounts: boolean;
  children?: ReactNode;
}) {
  const content = tileContent(module.id, glances, { size, hideAmounts });
  const header = <TileHeader module={module} size={size}>{children}</TileHeader>;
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
        <div className="mt-auto flex items-end justify-between gap-2">
          {text}
          {size === "small" && content?.mini}
        </div>
        {!content?.visual && !content?.mini && <Watermark id={module.id} large={size === "hero" || size === "full"} />}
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
