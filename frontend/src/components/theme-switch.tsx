"use client";

import { THEME_CHOICES, type ThemeChoice } from "@backend/shared/appearance";
import { type LucideIcon, Monitor, Moon, Sun } from "lucide-react";
import { useId } from "react";
import { useAppearance } from "@/components/appearance";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

const ICONS: Record<ThemeChoice, LucideIcon> = { dark: Moon, light: Sun, system: Monitor };

/** Dark, light, or as the device is set. */
export function ThemeSwitch({ className }: { className?: string }) {
  const { appearance, change } = useAppearance();
  const name = useId();
  return (
    <div role="radiogroup" aria-label={t("appearance.theme")} className={cn("grid grid-cols-3 gap-1 rounded-xl bg-white/6 p-1", className)}>
      {THEME_CHOICES.map((choice) => {
        const Icon = ICONS[choice];
        return (
          <label
            key={choice}
            className="flex min-h-11 cursor-pointer items-center justify-center gap-1.5 rounded-lg px-2 text-xs font-medium text-zinc-400 transition-colors hover:text-foreground has-checked:bg-brand has-checked:text-on-brand has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-brand"
          >
            <input
              type="radio"
              name={name}
              value={choice}
              checked={appearance.theme === choice}
              onChange={() => change({ theme: choice })}
              className="sr-only"
            />
            <Icon className="size-4 max-[22rem]:hidden" aria-hidden="true" />
            {t(`appearance.theme.${choice}`)}
          </label>
        );
      })}
    </div>
  );
}
