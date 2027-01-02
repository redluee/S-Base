"use client";

import { Menu } from "@base-ui/react/menu";
import { ChartNoAxesColumn, Check, ChevronDown, Eye, EyeOff, GripVertical, type LucideIcon, Minus, Plus, RotateCcw } from "lucide-react";
import type { ReactNode } from "react";
import { moduleColor } from "@/lib/appearance-css";
import { t } from "@/lib/lang";
import { type AppModule } from "@/lib/modules";
import { cn } from "@/lib/utils";
import type { PlacedTile, TileSize, Visibility } from "./tile-layout";

const headerButton =
  "pointer-events-auto -m-3 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-2 focus-visible:ring-(--module-color) lg:-m-2";

const VISIBILITIES: { value: Visibility; icon: LucideIcon }[] = [
  { value: "all", icon: Eye },
  { value: "chart", icon: ChartNoAxesColumn },
  { value: "none", icon: EyeOff },
];

/** How much a money tile shows. Always an explicit choice, so amounts never appear by tapping through the options. */
export function VisibilityMenu({ module, value, onChange }: { module: AppModule; value: Visibility; onChange: (value: Visibility) => void }) {
  const Icon = VISIBILITIES.find((option) => option.value === value)!.icon;
  return (
    <Menu.Root modal={false}>
      <Menu.Trigger aria-label={t("dashboard.visibility.label", { module: t(module.title) })} className={headerButton}>
        <Icon className="size-4" aria-hidden="true" />
      </Menu.Trigger>
      <Menu.Portal>
        <Menu.Positioner sideOffset={8} align="end" collisionPadding={16} className="z-50">
          <Menu.Popup
            style={moduleColor(module.id)}
            className="w-64 rounded-2xl bg-popover p-1.5 text-popover-foreground shadow-2xl ring-1 ring-foreground/10 outline-none duration-150 data-open:animate-in data-open:fade-in data-open:zoom-in-95"
          >
            <Menu.RadioGroup value={value} onValueChange={(next) => onChange(next as Visibility)}>
              {VISIBILITIES.map((option) => (
                <Menu.RadioItem
                  key={option.value}
                  value={option.value}
                  closeOnClick
                  className="flex min-h-13 cursor-pointer items-center gap-3 rounded-xl px-3 outline-none data-highlighted:bg-accent"
                >
                  <option.icon className="size-4.5 shrink-0 text-muted-foreground" aria-hidden="true" />
                  <span className="min-w-0 flex-1">
                    <span className="block text-sm font-medium">{t(`dashboard.visibility.${option.value}`)}</span>
                    <span className="block text-xs text-muted-foreground">{t(`dashboard.visibility.${option.value}Hint`)}</span>
                  </span>
                  <Menu.RadioItemIndicator>
                    <Check className="size-4 text-(--module-color)" aria-hidden="true" />
                  </Menu.RadioItemIndicator>
                </Menu.RadioItem>
              ))}
            </Menu.RadioGroup>
          </Menu.Popup>
        </Menu.Positioner>
      </Menu.Portal>
    </Menu.Root>
  );
}

export function ReopenButton({ title, onClick }: { title: string; onClick: () => void }) {
  return (
    <button type="button" onClick={onClick} aria-label={t("dashboard.layout.reopen", { module: title })} className={headerButton}>
      <ChevronDown className="size-4" aria-hidden="true" />
    </button>
  );
}

function SizeButton({ label, disabled, onClick, children }: { label: string; disabled: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      onClick={disabled ? undefined : onClick}
      aria-label={label}
      aria-disabled={disabled}
      className="flex size-11 cursor-pointer items-center justify-center rounded-full transition-colors outline-none hover:bg-white/10 focus-visible:ring-2 focus-visible:ring-(--module-color) aria-disabled:cursor-default aria-disabled:text-white/25 aria-disabled:hover:bg-transparent"
    >
      {children}
    </button>
  );
}

/** Laid over a tile while the layout is being changed: a grip on its badge and buttons to contract or expand it. */
export function TileEditControls({ tile, title, onResize, onStep }: {
  tile: PlacedTile;
  title: string;
  onResize: (size: TileSize | "reopen") => void;
  onStep: (step: -1 | 1) => void;
}) {
  const { smaller, larger, size } = tile;
  const compact = size === "compact";
  return (
    <>
      <button
        type="button"
        data-grip
        aria-label={t("dashboard.layout.move", { module: title })}
        onKeyDown={(event) => {
          const step = ["ArrowLeft", "ArrowUp"].includes(event.key) ? -1 : ["ArrowRight", "ArrowDown"].includes(event.key) ? 1 : null;
          if (!step) return;
          event.preventDefault();
          onStep(step);
        }}
        className={cn(
          "absolute left-2 z-10 flex size-11 cursor-grab touch-none items-center justify-center rounded-[13px] bg-(--module-color) text-zinc-950 outline-none focus-visible:ring-2 focus-visible:ring-white active:cursor-grabbing",
          compact ? "top-1/2 -translate-y-1/2" : size === "small" ? "top-2 lg:top-3.5 lg:left-3.5" : "top-3 left-3 lg:top-4.5 lg:left-4.5",
        )}
      >
        <GripVertical className="size-5" aria-hidden="true" />
      </button>
      <div className={cn("absolute right-1.5 z-10 flex rounded-full bg-zinc-950 ring-1 ring-white/15", compact ? "top-1/2 -translate-y-1/2" : "bottom-1.5 lg:right-2.5 lg:bottom-2.5")}>
        {!compact && (
          <SizeButton label={t("dashboard.layout.smaller", { module: title })} disabled={!smaller} onClick={() => smaller && onResize(smaller)}>
            <Minus className="size-4.5" aria-hidden="true" />
          </SizeButton>
        )}
        <SizeButton label={t("dashboard.layout.larger", { module: title })} disabled={!larger} onClick={() => larger && onResize(compact ? "reopen" : larger)}>
          <Plus className="size-4.5" aria-hidden="true" />
        </SizeButton>
      </div>
    </>
  );
}

/** Stays in reach at the bottom of the screen while the layout is being changed. */
export function EditBar({ onReset, onDone }: { onReset: () => void; onDone: () => void }) {
  return (
    <div className="stick-bottom fixed inset-x-0 bottom-0 z-40 flex justify-center px-4 pb-[max(1rem,env(safe-area-inset-bottom))] duration-300 pointer-events-none animate-in fade-in slide-in-from-bottom-4">
      <div role="group" aria-label={t("dashboard.layout.edit")} className="pointer-events-auto flex max-w-full items-center gap-1 rounded-full bg-zinc-900 p-1.5 shadow-2xl ring-1 ring-white/15">
        <p className="hidden pr-4 pl-3.5 text-[0.8125rem] text-muted-foreground sm:block">{t("dashboard.layout.hint")}</p>
        <button
          type="button"
          onClick={onReset}
          className="flex min-h-11 cursor-pointer items-center gap-2 rounded-full px-4 text-[0.8125rem] font-medium whitespace-nowrap text-zinc-300 transition-colors outline-none hover:bg-white/10 hover:text-foreground focus-visible:ring-2 focus-visible:ring-brand"
        >
          <RotateCcw className="size-4" aria-hidden="true" />
          {t("dashboard.layout.reset")}
        </button>
        <button
          type="button"
          onClick={onDone}
          className="min-h-11 cursor-pointer rounded-full bg-brand px-6 text-[0.8125rem] font-semibold text-zinc-950 transition-opacity outline-none hover:opacity-90 focus-visible:ring-2 focus-visible:ring-white"
        >
          {t("dashboard.layout.done")}
        </button>
      </div>
    </div>
  );
}
