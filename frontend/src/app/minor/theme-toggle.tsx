"use client";

import { Moon, Sun } from "lucide-react";
import { useAppearance } from "@/components/appearance";
import { t } from "@/lib/lang";

/** Switches the whole app; here because the minor is often shown to others. */
export function ThemeToggle() {
  const { scheme, change } = useAppearance();
  const isLight = scheme === "light";
  const label = isLight ? t("Dark theme") : t("Light theme");
  return (
    <button
      type="button"
      onClick={() => change({ theme: isLight ? "dark" : "light" })}
      aria-label={label}
      title={label}
      className="ml-auto shrink-0 flex items-center justify-center size-11 sm:size-8 rounded-lg border border-white/10 text-zinc-400 hover:text-zinc-200 hover:bg-zinc-800/50 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand"
    >
      {isLight ? <Moon className="size-4" /> : <Sun className="size-4" />}
    </button>
  );
}
