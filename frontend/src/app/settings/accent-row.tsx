"use client";

import { ACCENT_PRESETS, type AccentTarget, BRAND_COLOR, identityOf } from "@backend/shared/appearance";
import { inkOn } from "@backend/shared/color";
import { Check, ChevronDown, Pipette } from "lucide-react";
import { type CSSProperties, useId } from "react";
import { useAppearance } from "@/components/appearance";
import { Logo } from "@/components/logo";
import { ModuleBadge } from "@/components/module-icon";
import { t } from "@/lib/lang";
import { moduleById } from "@/lib/modules";
import { cn } from "@/lib/utils";

const SWATCH =
  "relative flex size-11 cursor-pointer items-center justify-center rounded-full ring-1 ring-foreground/15 ring-inset transition-transform hover:scale-105 active:scale-95 has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-foreground";

const swatch = (color: string): CSSProperties => ({ backgroundColor: color, color: inkOn(color) });

/** One colour: what it is now, and opened up everything it can become. */
export function AccentRow({ target, open, onToggle }: { target: AccentTarget; open: boolean; onToggle: () => void }) {
  const { appearance, change } = useAppearance();
  const panel = useId();
  const own = appearance.accents[target];
  const shown = own ?? (target === "app" ? BRAND_COLOR : identityOf(appearance, target));
  const isPreset = ACCENT_PRESETS.some((preset) => preset === own);
  const name = target === "app" ? t("appearance.app") : t(moduleById(target).title);
  const pick = (color: string | null) => change({ accents: { [target]: color } });

  return (
    <li>
      <button
        type="button"
        onClick={onToggle}
        aria-expanded={open}
        aria-controls={panel}
        aria-label={t("appearance.pick", { name })}
        className="flex min-h-16 w-full cursor-pointer items-center gap-3 px-4 py-3 text-left transition-colors hover:bg-white/5 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand"
      >
        {target === "app" ? (
          <span className="flex size-10 shrink-0 items-center justify-center rounded-[12px] bg-(--accent-app)/12">
            <Logo width={28} className="text-(--accent-app)" />
          </span>
        ) : (
          <ModuleBadge id={target} />
        )}
        <span className="min-w-0 flex-1">
          <span className="block truncate text-sm font-medium">{name}</span>
          <span className="block text-xs text-muted-foreground">
            {target === "app" ? t("appearance.appHint") : own ? own.toUpperCase() : t("appearance.standardModule")}
          </span>
        </span>
        <span aria-hidden="true" style={swatch(shown)} className="size-6 shrink-0 rounded-full ring-1 ring-foreground/15 ring-inset" />
        <ChevronDown
          aria-hidden="true"
          className={cn("size-4 shrink-0 text-muted-foreground transition-transform duration-200", open && "rotate-180")}
        />
      </button>
      {open && (
        <div id={panel} className="space-y-3 px-4 pt-1 pb-4">
          <div className="flex flex-wrap gap-2.5">
            {ACCENT_PRESETS.map((color) => (
              <button
                key={color}
                type="button"
                onClick={() => pick(color)}
                aria-pressed={own === color}
                aria-label={t("appearance.preset", { color })}
                style={swatch(color)}
                className={SWATCH}
              >
                {own === color && <Check className="size-5" aria-hidden="true" />}
              </button>
            ))}
            <label
              title={t("appearance.custom")}
              style={own && !isPreset ? swatch(own) : undefined}
              className={cn(SWATCH, !(own && !isPreset) && "bg-secondary text-foreground")}
            >
              {own && !isPreset ? <Check className="size-5" aria-hidden="true" /> : <Pipette className="size-4.5" aria-hidden="true" />}
              <input
                type="color"
                value={shown}
                onChange={(event) => pick(event.target.value.toLowerCase())}
                aria-label={t("appearance.custom")}
                className="absolute inset-0 size-full cursor-pointer opacity-0"
              />
            </label>
          </div>
          {own && (
            <button
              type="button"
              onClick={() => pick(null)}
              className="min-h-11 cursor-pointer text-sm font-medium text-muted-foreground underline-offset-4 hover:text-foreground hover:underline"
            >
              {t("appearance.useStandard")}
            </button>
          )}
        </div>
      )}
    </li>
  );
}
