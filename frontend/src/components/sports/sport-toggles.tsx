import type { Sport } from "@backend/types/workout";
import { Pencil, Plus } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { SportIcon } from "./sport-icon";

export const CHOICE =
  "flex min-h-11 cursor-pointer items-center rounded-xl outline-none transition-colors focus-visible:ring-2 focus-visible:ring-white disabled:cursor-default disabled:opacity-60";
export const PICKED = "bg-(--module-color) text-zinc-950";
export const IDLE = "bg-white/[0.07] hover:bg-white/[0.12]";

/** The user's own sports: a tap logs or removes one, or opens it while editing. */
export function SportToggles({ sports, logged, busy, editing = false, loggable = true, onPick, onAdd }: {
  sports: Sport[];
  logged: Set<number>;
  busy: boolean;
  editing?: boolean;
  loggable?: boolean;
  onPick: (sport: Sport, logged: boolean) => void;
  onAdd?: () => void;
}) {
  return (
    <div role="group" aria-label={t("dashboard.sport.which")} className="grid grid-cols-2 gap-2 sm:grid-cols-3">
      {sports.map((sport) => {
        const on = logged.has(sport.sportId);
        return (
          <button
            key={sport.sportId}
            type="button"
            aria-pressed={editing ? undefined : on}
            aria-label={editing ? t("workout.sports.edit", { name: sport.name }) : undefined}
            disabled={busy || (!editing && !loggable)}
            onClick={() => onPick(sport, on)}
            className={cn(CHOICE, "gap-3 px-3 text-left text-sm font-medium", on && !editing ? PICKED : IDLE)}
          >
            <SportIcon icon={sport.icon} className="size-5 shrink-0" />
            <span className="min-w-0 flex-1 truncate">{sport.name}</span>
            {editing && <Pencil className="size-3.5 shrink-0 text-muted-foreground" aria-hidden="true" />}
          </button>
        );
      })}
      {onAdd && (
        <button
          type="button"
          onClick={onAdd}
          className={cn(CHOICE, "gap-3 border border-dashed border-white/25 px-3 text-sm font-medium text-muted-foreground hover:bg-white/[0.07]")}
        >
          <Plus className="size-5 shrink-0" aria-hidden="true" />
          <span className="truncate">{t("workout.sports.new")}</span>
        </button>
      )}
    </div>
  );
}
