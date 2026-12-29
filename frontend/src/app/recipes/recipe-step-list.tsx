"use client";

import type { Dispatch, SetStateAction } from "react";
import { GripVertical, X, ChevronUp, ChevronDown, Plus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { t } from "@/lib/lang";
import { useRowReorder } from "./use-row-reorder";

export interface StepRow {
  id: string;
  description: string;
}

interface RecipeStepListProps {
  steps: StepRow[];
  onChange: Dispatch<SetStateAction<StepRow[]>>;
}

export function RecipeStepList({ steps, onChange }: RecipeStepListProps) {
  const { container, dragIndex, move, handle, dropZone } = useRowReorder(steps, onChange);

  function addStep() {
    const id = `step-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`;
    onChange((rows) => [...rows, { id, description: "" }]);
    requestAnimationFrame(() => {
      requestAnimationFrame(() => {
        document.getElementById(`step-desc-${id}`)?.focus();
      });
    });
  }

  function removeStep(id: string) {
    onChange((rows) => rows.filter((row) => row.id !== id));
  }

  function updateStep(id: string, value: string) {
    onChange((rows) => rows.map((row) => (row.id === id ? { ...row, description: value } : row)));
  }

  return (
    <div className="bg-card ring-1 ring-foreground/10 rounded-xl p-4 sm:p-6">
      <h2 className="text-sm font-medium text-muted-foreground mb-4">{t("Steps")}</h2>

      <div
        ref={container}
        {...dropZone}
        className="flex flex-col gap-2"
      >
        {steps.length === 0 && (
          <p className="text-sm text-muted-foreground py-6 sm:py-8 text-center">
            {t("No steps yet.")}
          </p>
        )}
        {steps.map((step, i) => (
          <div
            key={step.id}
            className={`flex items-stretch gap-2 rounded-lg border border-border/50 bg-white/[0.02] p-2 sm:p-2.5 transition-colors hover:border-border/80 ${dragIndex === i ? "opacity-50" : ""}`}
          >
            <div
              {...handle(i)}
              aria-label={t("recipes.moveRow", { name: `${t("Step")} ${i + 1}` })}
              className="hidden shrink-0 cursor-grab items-center justify-center rounded focus-visible:outline-2 focus-visible:outline-brand active:cursor-grabbing sm:flex"
            >
              <GripVertical className="size-4 text-muted-foreground/60 pointer-events-none" aria-hidden="true" />
            </div>
            <div className="flex items-center justify-center shrink-0">
              <div className="flex items-center justify-center w-7 h-7 rounded-full border-2 border-brand text-brand text-xs font-bold">
                {i + 1}
              </div>
            </div>
            <div className="flex-1 min-w-0 flex items-stretch">
              <Textarea
                id={`step-desc-${step.id}`}
                value={step.description}
                onChange={(e) => updateStep(step.id, e.target.value)}
                onInput={(e) => {
                  const el = e.currentTarget;
                  el.style.height = "auto";
                  el.style.height = el.scrollHeight + "px";
                }}
                placeholder={t("Step") + ` ${i + 1}...`}
                aria-label={`${t("Step")} ${i + 1}`}
                className="min-h-[44px] h-full w-full border-0 bg-transparent px-2.5 text-sm leading-relaxed resize-none focus-visible:ring-0 pb-2.5"
              />
            </div>
            <div className="flex flex-col items-center justify-center gap-1.5 shrink-0">
              <Button
                type="button"
                variant="ghost"
                size="icon"
                onClick={() => removeStep(step.id)}
                className="text-muted-foreground hover:text-red-400 hover:bg-red-950/50 transition-all active:scale-[0.92]"
                aria-label={t("recipes.removeRow", { name: `${t("Step")} ${i + 1}` })}
              >
                <X className="size-3.5" />
              </Button>
              <div className="flex sm:hidden gap-1">
                <button
                  type="button"
                  aria-label={t("recipes.moveUp", { name: `${t("Step")} ${i + 1}` })}
                  onClick={() => move(i, i - 1)}
                  disabled={i === 0}
                  className="max-sm:size-11 h-8 w-8 flex items-center justify-center rounded text-muted-foreground/60 hover:text-foreground disabled:opacity-20 disabled:pointer-events-none transition-colors hover:bg-white/5"
                >
                  <ChevronUp className="size-4" />
                </button>
                <button
                  type="button"
                  aria-label={t("recipes.moveDown", { name: `${t("Step")} ${i + 1}` })}
                  onClick={() => move(i, i + 1)}
                  disabled={i === steps.length - 1}
                  className="max-sm:size-11 h-8 w-8 flex items-center justify-center rounded text-muted-foreground/60 hover:text-foreground disabled:opacity-20 disabled:pointer-events-none transition-colors hover:bg-white/5"
                >
                  <ChevronDown className="size-4" />
                </button>
              </div>
            </div>
          </div>
        ))}
      </div>

      <Button
        type="button"
        variant="outline"
        onClick={addStep}
        className="w-full mt-3 border-border transition-all active:scale-[0.97] text-xs sm:text-sm h-9 sm:h-8"
      >
        <Plus className="size-3.5" />
        {t("Add step")}
      </Button>
    </div>
  );
}
