"use client";

import { forwardRef, type KeyboardEvent } from "react";
import { ChevronDown, Dumbbell } from "lucide-react";
import { ExerciseCategorySelector } from "@/app/workouts/(main)/exercises/exercise-category-selector";
import { compactTagLabel, exerciseTagLabels } from "@/app/workouts/session/workout-exercise-card-utils";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

interface WeightTypeChipProps {
  category: string;
  equipment: string;
  isAssisted: boolean;
  open: boolean;
  panelId: string;
  onToggle: () => void;
}

export const WeightTypeChip = forwardRef<HTMLButtonElement, WeightTypeChipProps>(function WeightTypeChip(
  { category, equipment, isAssisted, open, panelId, onToggle },
  ref,
) {
  const labels = exerciseTagLabels(category, equipment, isAssisted);
  return (
    <button
      ref={ref}
      type="button"
      aria-expanded={open}
      aria-controls={panelId}
      aria-label={`${t("Manage category and equipment")}: ${labels.join(", ")}`}
      title={labels.join(" · ")}
      onClick={onToggle}
      className="group/chip inline-flex min-h-11 max-w-full min-w-0 items-center outline-none cursor-pointer"
    >
      <span
        className={cn(
          "inline-flex h-7 min-w-0 items-center gap-1.5 rounded-full px-2.5 text-xs transition-colors group-focus-visible/chip:ring-3 group-focus-visible/chip:ring-ring/50",
          open
            ? "bg-white/[0.1] text-foreground"
            : "bg-white/[0.04] text-muted-foreground group-hover/chip:bg-white/[0.08] group-hover/chip:text-foreground"
        )}
      >
        <Dumbbell className="size-3.5 shrink-0" aria-hidden="true" />
        <span className="truncate">{compactTagLabel(labels)}</span>
        <ChevronDown
          className={cn("size-3 shrink-0 opacity-70 motion-safe:transition-transform motion-safe:duration-200", open && "rotate-180")}
          aria-hidden="true"
        />
      </span>
    </button>
  );
});

interface WeightTypePanelProps {
  id: string;
  open: boolean;
  category: string;
  equipment: string;
  isAssisted: boolean;
  onChange: (category: string, equipment: string, isAssisted?: boolean) => void;
  onToggleAssisted: (val: boolean) => void;
  onClose: () => void;
}

export const WeightTypePanel = forwardRef<HTMLDivElement, WeightTypePanelProps>(function WeightTypePanel(
  { id, open, category, equipment, isAssisted, onChange, onToggleAssisted, onClose },
  ref,
) {
  const handleKeyDown = (event: KeyboardEvent) => {
    if (event.key !== "Escape") return;
    event.stopPropagation();
    onClose();
  };

  return (
    <div ref={ref} id={id} hidden={!open} onKeyDown={handleKeyDown} className="mb-3">
      {open && (
        <div className="motion-safe:animate-[todo-fade-up_180ms_cubic-bezier(0.23,1,0.32,1)]">
          <ExerciseCategorySelector
            category={category}
            equipment={equipment}
            readOnlyCategory={true}
            onChange={onChange}
            isAssisted={isAssisted}
            onToggleAssisted={onToggleAssisted}
          />
        </div>
      )}
    </div>
  );
});
