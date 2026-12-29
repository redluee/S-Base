"use client";

import type { StoryStatus } from "@backend/shared/minor";
import { ExternalLink, ChevronDown, ChevronUp, CheckSquare, Square } from "lucide-react";
import Link from "next/link";
import { t } from "@/lib/lang";
import { toExternalHref } from "@/lib/uri";
import { cn } from "@/lib/utils";
import { StoryTypeBadge, getStoryTypeDetails, STORY_TYPE_HOVER_BORDER, STORY_TYPE_HOVER_TEXT } from "@/app/minor/story-type-badge";
import type { MinorSprint, MinorStoryWithSprint, MinorStoryType } from "@/lib/api";
import { learningOutcomeShort } from "@/app/minor/learning-outcomes";

interface StoryCardProps {
  story: MinorStoryWithSprint;
  storyTypes?: MinorStoryType[];
  sprints?: MinorSprint[];
  isExpanded: boolean;
  onView: () => void;
  onToggleExpand: () => void;
  onToggleCriterion: (criterionId: number, isCompleted: boolean) => void;
  onStatusChange: (storyId: number, newStatus: StoryStatus) => void;
}

export function StoryCard({
  story,
  storyTypes = [],
  isExpanded,
  onView,
  onToggleExpand,
  onToggleCriterion,
  onStatusChange,
}: StoryCardProps) {
  const criteria = story.criteria || [];
  const completedCriteria = criteria.filter((c) => c.isCompleted).length;
  const totalCriteria = criteria.length;
  const criteriaPct = totalCriteria > 0 ? Math.round((completedCriteria / totalCriteria) * 100) : 0;
  const typeDetails = getStoryTypeDetails(story.storyTypeCode, storyTypes);

  return (
    <div
      style={{ ["--story-type-color" as string]: typeDetails.color } as React.CSSProperties}
      className={`p-4 sm:p-6 rounded-2xl bg-zinc-900/80 border border-white/10 ${STORY_TYPE_HOVER_BORDER} hover:bg-zinc-800/40 transition-all space-y-3 sm:space-y-4 relative group`}
    >
      <div className="space-y-2">
        <div className="flex items-center justify-between gap-2.5">
          <div className="flex items-center gap-2 flex-wrap">
            <StoryTypeBadge code={story.storyTypeCode} storyTypes={storyTypes} showName hideNameOnMobile size="sm" />

            {story.storyNumber && (
              <span className="text-xs font-mono font-bold text-zinc-300 bg-zinc-950 px-2 py-0.5 rounded border border-white/5 shrink-0">
                {story.storyNumber}
              </span>
            )}

            {story.sprintNumber ? (
              <Link
                href={`/minor/sprints/${story.sprintId}`}
                className="relative z-10 text-xs font-mono font-semibold px-2 py-0.5 rounded bg-zinc-950 border border-white/10 text-zinc-400 hover:text-white hover:border-brand/40 transition-all flex items-center gap-1 shrink-0"
                title={story.sprintName || undefined}
              >
                <span>{story.sprintNumber}</span>
                <ExternalLink className="size-2.5 opacity-60" />
              </Link>
            ) : (
              <span className="text-xs font-mono font-semibold px-2 py-0.5 rounded bg-zinc-950 border border-amber-500/20 text-amber-400/80 shrink-0">
                {t("Concept")}
              </span>
            )}
          </div>

          <div className="relative z-10 flex items-center gap-2 shrink-0 ml-auto">
            {/* Learning Outcomes for desktop */}
            <div className="hidden sm:flex items-center gap-1">
              {story.learningOutcomes.map((lu) => (
                <span
                  key={lu}
                  title={learningOutcomeShort(lu) ? `LU ${lu} · ${learningOutcomeShort(lu)}` : `LU ${lu}`}
                  className="text-xs font-mono font-bold px-2 py-0.5 rounded bg-zinc-800 text-zinc-300 border border-white/5 whitespace-nowrap"
                >
                  LU {lu}
                </span>
              ))}
            </div>

            <select
              aria-label={`${t("Status")}: ${story.title}`}
              value={story.status}
              onChange={(e) => onStatusChange(story.id, e.target.value as StoryStatus)}
              className={`text-xs font-semibold uppercase px-2.5 py-1 rounded-lg border cursor-pointer ${
                story.status === "done"
                  ? "bg-emerald-500/10 border-emerald-500/30 text-emerald-400"
                  : story.status === "in_progress"
                  ? "bg-amber-500/10 border-amber-500/30 text-amber-400"
                  : "bg-zinc-800 border-white/10 text-zinc-300"
              }`}
            >
              <option value="todo">{t("To Do")}</option>
              <option value="in_progress">{t("Bezig")}</option>
              <option value="done">{t("Voltooid")}</option>
            </select>
          </div>
        </div>

        <h3 className={`text-base sm:text-lg font-bold text-white tracking-tight break-words ${STORY_TYPE_HOVER_TEXT} transition-colors`}>
          <button
            type="button"
            onClick={onView}
            className="cursor-pointer text-left after:absolute after:inset-0 after:rounded-2xl focus-visible:outline-none focus-visible:after:ring-2 focus-visible:after:ring-brand"
          >
            {story.title}
          </button>
        </h3>

        {/* Mobile Learning Outcomes row */}
        {story.learningOutcomes && story.learningOutcomes.length > 0 && (
          <div className="flex sm:hidden items-center gap-1 flex-wrap pt-0.5">
            {story.learningOutcomes.map((lu) => (
              <span
                key={lu}
                title={learningOutcomeShort(lu) ? `LU ${lu} · ${learningOutcomeShort(lu)}` : `LU ${lu}`}
                className="text-[11px] font-mono font-bold px-2 py-0.5 rounded bg-zinc-800 text-zinc-300 border border-white/5 whitespace-nowrap"
              >
                LU {lu}
              </span>
            ))}
          </div>
        )}
      </div>

      {(story.asA || story.iWant || story.soThat) && (
        <div className="p-4 rounded-xl bg-zinc-950/60 border border-white/5 text-sm text-zinc-300 space-y-1 leading-relaxed">
          <p className="break-words">
            <span className="text-zinc-400 font-semibold">{t("Als [rol]")}: </span>
            {story.asA || "-"}
          </p>
          <p className="break-words">
            <span className="text-zinc-400 font-semibold">{t("wil ik [wens]")}: </span>
            {story.iWant || "-"}
          </p>
          <p className="break-words">
            <span className="text-zinc-400 font-semibold">{t("zodat [doel]")}: </span>
            {story.soThat || "-"}
          </p>
        </div>
      )}

      <div className="flex items-center justify-between gap-3 pt-1 border-t border-white/5">
        <div className="flex items-center gap-3 sm:gap-4 text-xs sm:text-sm text-zinc-400 flex-wrap">
          {totalCriteria > 0 ? (
            <div className="flex items-center gap-2">
              <span className="font-semibold text-zinc-300 whitespace-nowrap">
                {completedCriteria}/{totalCriteria} {t("criteria")}
              </span>
              <div className="w-16 h-1.5 bg-zinc-800 rounded-full overflow-hidden">
                <div
                  className={`h-full transition-all ${
                    criteriaPct === 100 ? "bg-emerald-400" : "bg-brand"
                  }`}
                  style={{ width: `${criteriaPct}%` }}
                />
              </div>
            </div>
          ) : (
            <span className="text-zinc-500 italic">{t("Geen criteria")}</span>
          )}

          {story.evidence && story.evidence.length > 0 && (
            <span className="text-zinc-400 whitespace-nowrap">
              {story.evidence.length} {story.evidence.length === 1 ? t("bewijsstuk") : t("bewijsstukken")}
            </span>
          )}
        </div>

        {totalCriteria > 0 && (
          <div className="relative z-10 flex items-center gap-2 shrink-0 ml-auto">
            <button
              type="button"
              onClick={onToggleExpand}
              aria-expanded={isExpanded}
              className="min-h-11 sm:min-h-0 text-xs sm:text-sm text-zinc-400 hover:text-white flex items-center gap-1 font-medium transition-colors cursor-pointer"
            >
              <span className="hidden sm:inline">{isExpanded ? t("Criteria verbergen") : t("Criteria bekijken")}</span>
              <span className="sm:hidden">{t("Criteria")}</span>
              {isExpanded ? <ChevronUp className="size-4" /> : <ChevronDown className="size-4" />}
            </button>
          </div>
        )}
      </div>

      {isExpanded && (
        <div
          className="relative z-10 p-4 sm:p-5 rounded-xl bg-zinc-950 border border-white/5 space-y-4 divide-y divide-white/5 *:pb-4 *:last:pb-0 animate-in fade-in duration-150"
        >
          <CriteriaList title={t("Acceptatiecriteria")} criteria={criteria.filter((c) => c.type === "acceptance")} onToggle={onToggleCriterion} />

          <CriteriaList title={t("Kwaliteitscriteria")} criteria={criteria.filter((c) => c.type === "quality")} onToggle={onToggleCriterion} />

          {story.evidence && story.evidence.length > 0 && (
            <div className="space-y-2.5">
              <div className="text-xs font-bold text-zinc-200 uppercase tracking-wider">
                {t("Bewijsstukken & resultaten")}
              </div>
              <div className="flex flex-wrap gap-2">
                {story.evidence.map((ev) => (
                  <a
                    key={ev.id}
                    href={toExternalHref(ev.url)}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-zinc-900 border border-white/10 text-xs sm:text-sm text-zinc-300 hover:text-white hover:border-brand/40 transition-colors"
                  >
                    <span className="break-all">{ev.title}</span>
                    <ExternalLink className="size-3.5 text-zinc-500 shrink-0" />
                  </a>
                ))}
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function CriteriaList({
  title,
  criteria,
  onToggle,
}: {
  title: string;
  criteria: NonNullable<MinorStoryWithSprint["criteria"]>;
  onToggle: (criterionId: number, isCompleted: boolean) => void;
}) {
  if (!criteria.length) return null;
  return (
    <div className="space-y-2.5">
      <div className="text-xs font-bold tracking-wider text-zinc-200 uppercase">{title}</div>
      <div className="overflow-x-hidden">
        {criteria.map((criterion) => {
          const Icon = criterion.isCompleted ? CheckSquare : Square;
          return (
            <button
              key={criterion.id}
              type="button"
              role="checkbox"
              aria-checked={criterion.isCompleted}
              onClick={() => onToggle(criterion.id, !criterion.isCompleted)}
              className={cn(
                "group/criterion flex min-h-11 w-full cursor-pointer items-start gap-2.5 rounded-lg py-2 text-left text-sm focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none focus-visible:ring-inset sm:min-h-0 sm:py-1",
                (criterion.indent ?? 0) > 0 && "pl-6 sm:pl-8",
              )}
            >
              <Icon
                className={cn(
                  "mt-0.5 size-4.5 shrink-0 transition-colors",
                  criterion.isCompleted ? "text-emerald-400" : "text-zinc-400 group-hover/criterion:text-brand",
                )}
              />
              <span
                className={cn(
                  "min-w-0 flex-1 leading-relaxed break-words",
                  criterion.isCompleted ? "text-zinc-400 line-through" : "text-zinc-200",
                )}
              >
                {criterion.text}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
