"use client";

import type { CriterionType } from "@backend/shared/minor";
import { CheckSquare, Square } from "lucide-react";
import { t } from "@/lib/lang";
import type { MinorStory } from "@/lib/api";
import { cn } from "@/lib/utils";

export const CRITERIA_TITLE: Record<CriterionType, string> = {
  acceptance: "Acceptatiecriteria",
  quality: "Kwaliteitscriteria",
};

type Criteria = NonNullable<MinorStory["criteria"]>;

export function criteriaOf(story: Pick<MinorStory, "criteria">, type: CriterionType): Criteria {
  return (story.criteria ?? []).filter((criterion) => criterion.type === type).sort((a, b) => a.orderIndex - b.orderIndex);
}

/** The criteria of a story as checkboxes. */
export function CriteriaList({
  criteria,
  onToggle,
  accent = "var(--sb-brand)",
}: {
  criteria: Criteria;
  onToggle: (criterionId: number, isCompleted: boolean) => void;
  accent?: string;
}) {
  if (criteria.length === 0) return <p className="py-1 text-sm text-zinc-400 italic">{t("Geen criteria opgegeven.")}</p>;
  return (
    <div style={{ ["--criterion" as string]: accent }}>
      {criteria.map((criterion, index) => {
        const Icon = criterion.isCompleted ? CheckSquare : Square;
        const isSub = (criterion.indent ?? 0) > 0;
        return (
          <button
            key={criterion.id}
            type="button"
            role="checkbox"
            aria-checked={criterion.isCompleted}
            onClick={() => onToggle(criterion.id, !criterion.isCompleted)}
            className={cn(
              "group/criterion flex min-h-11 w-full cursor-pointer items-start gap-2.5 rounded-lg py-2 text-left text-sm focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none focus-visible:ring-inset sm:min-h-0 sm:py-1",
              isSub && "relative pl-6 before:absolute before:inset-y-0 before:left-2 before:w-0.5 before:bg-[color-mix(in_oklab,var(--criterion)_40%,transparent)] sm:pl-8",
            )}
          >
            <Icon
              className={cn(
                "mt-0.5 size-4.5 shrink-0 transition-colors",
                criterion.isCompleted ? "text-[var(--criterion)]" : "text-zinc-400 group-hover/criterion:text-[var(--criterion)]",
              )}
            />
            <span
              className={cn(
                "min-w-0 flex-1 leading-relaxed break-words",
                criterion.isCompleted ? "text-zinc-400 line-through" : "text-zinc-200",
              )}
            >
              <span className="mr-1.5 font-mono text-xs text-zinc-400">{isSub ? "↳" : `${index + 1}.`}</span>
              {criterion.text}
            </span>
          </button>
        );
      })}
    </div>
  );
}
