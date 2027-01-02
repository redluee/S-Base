"use client";

import type { AccentTarget } from "@backend/shared/appearance";
import { RotateCcw } from "lucide-react";
import { useState } from "react";
import { useAppearance } from "@/components/appearance";
import { ThemeSwitch } from "@/components/theme-switch";
import { Button } from "@/components/ui/button";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { PageAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import type { ModuleId } from "@/lib/modules";
import { AccentRow } from "./accent-row";

export function SettingsClient({ modules }: { modules: ModuleId[] }) {
  const { appearance, scheme, change, error } = useAppearance();
  const { confirm, dialog } = useConfirm();
  const [opened, setOpened] = useState<AccentTarget | null>(null);
  const changed = Object.keys(appearance.accents) as AccentTarget[];

  async function resetAll() {
    const confirmed = await confirm(t("appearance.resetTitle"), {
      description: t("appearance.resetHint"),
      confirmLabel: t("appearance.resetConfirm"),
    });
    if (confirmed) change({ accents: Object.fromEntries(changed.map((target) => [target, null])) });
  }

  return (
    <div className="mx-auto flex w-full max-w-2xl flex-col gap-8 px-4 py-8 sm:px-6 sm:py-12">
      <PageAlert>{error}</PageAlert>
      <h1 className="font-display text-[clamp(1.75rem,5vw,3rem)] leading-[1.1]">{t("appearance.settings")}</h1>

      <section aria-labelledby="theme-title" className="flex flex-col gap-3">
        <h2 id="theme-title" className="text-base font-medium">{t("appearance.theme")}</h2>
        <ThemeSwitch />
        {appearance.theme === "system" && (
          <p className="text-sm text-muted-foreground">
            {t("appearance.systemHint", { theme: t(`appearance.theme.${scheme}`).toLowerCase() })}
          </p>
        )}
      </section>

      <section aria-labelledby="accents-title" className="flex flex-col gap-3">
        <div className="space-y-1">
          <h2 id="accents-title" className="text-base font-medium">{t("appearance.accents")}</h2>
          <p className="text-sm text-pretty text-muted-foreground">{t("appearance.accentsHint")}</p>
        </div>
        <ul className="divide-y divide-border overflow-hidden rounded-xl bg-card ring-1 ring-foreground/10">
          {(["app", ...modules] as const).map((target) => (
            <AccentRow
              key={target}
              target={target}
              open={opened === target}
              onToggle={() => setOpened(opened === target ? null : target)}
            />
          ))}
        </ul>
        {changed.length > 0 && (
          <Button variant="ghost" onClick={resetAll} className="min-h-11 self-start text-muted-foreground">
            <RotateCcw aria-hidden="true" />
            {t("appearance.resetAll")}
          </Button>
        )}
      </section>
      {dialog}
    </div>
  );
}
