"use client";

import { SPORT_ICONS, SPORT_NAME_LIMIT, type SportIconKey } from "@backend/shared/workout";
import type { Sport, SportInput } from "@backend/types/workout";
import { useId, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { SportIcon } from "./sport-icon";
import { CHOICE, IDLE, PICKED } from "./sport-toggles";

export function SportForm({ sport, busy, onSave, onCancel, onRemove }: {
  sport: Sport | null;
  busy: boolean;
  onSave: (input: SportInput) => void;
  onCancel: () => void;
  onRemove?: () => void;
}) {
  const nameId = useId();
  const [name, setName] = useState(sport?.name ?? "");
  const [icon, setIcon] = useState<SportIconKey | null>(sport?.icon ?? null);
  const suggestName = (key: SportIconKey) => {
    const untouched = !name.trim() || (icon !== null && name === t(`workout.sportIcon.${icon}`));
    if (untouched) setName(key === "other" ? "" : t(`workout.sportIcon.${key}`));
    setIcon(key);
  };
  return (
    <form
      className="flex flex-col gap-4"
      onSubmit={(event) => {
        event.preventDefault();
        if (name.trim() && icon) onSave({ name: name.trim(), icon });
      }}
    >
      <div role="group" aria-label={t("workout.sports.icon")} className="grid max-h-[34dvh] grid-cols-[repeat(auto-fill,minmax(3rem,1fr))] gap-1.5 overflow-y-auto p-0.5">
        {SPORT_ICONS.map((key) => (
          <button
            key={key}
            type="button"
            aria-pressed={key === icon}
            aria-label={t(`workout.sportIcon.${key}`)}
            title={t(`workout.sportIcon.${key}`)}
            onClick={() => suggestName(key)}
            className={cn(CHOICE, "h-12 justify-center", key === icon ? PICKED : IDLE)}
          >
            <SportIcon icon={key} className="size-6" />
          </button>
        ))}
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor={nameId}>{t("workout.sports.name")}</Label>
        <Input id={nameId} value={name} maxLength={SPORT_NAME_LIMIT} onChange={(event) => setName(event.target.value)} className="h-11" />
      </div>
      <div className="flex flex-wrap justify-end gap-2">
        {onRemove && (
          <Button type="button" variant="ghost" onClick={onRemove} disabled={busy} className="mr-auto min-h-11 text-destructive">
            {t("Delete")}
          </Button>
        )}
        <Button type="button" variant="outline" onClick={onCancel} className="min-h-11">
          {t("Cancel")}
        </Button>
        <Button type="submit" disabled={busy || !name.trim() || !icon} className="min-h-11 bg-(--module-color) font-semibold text-zinc-950">
          {t("Save")}
        </Button>
      </div>
    </form>
  );
}
