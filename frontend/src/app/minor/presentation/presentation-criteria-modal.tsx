"use client";

import { CRITERION_TYPES } from "@backend/shared/minor";
import { CheckCircle2, ListChecks, ShieldCheck, X } from "lucide-react";
import { t } from "@/lib/lang";
import { api, type MinorStory, type MinorStoryType } from "@/lib/api";
import { CRITERIA_TITLE, CriteriaList, criteriaOf } from "@/app/minor/criteria-list";
import { StoryTypeBadge, getStoryTypeDetails, readableTypeColor } from "@/app/minor/story-type-badge";
import { InlineAlert } from "@/components/ui/inline-alert";
import { useActionError } from "@/lib/use-action-error";
import type { StoryChanges } from "./sprint-presentation";
import { ModalOverlay } from "@/components/ui/modal-overlay";

interface PresentationCriteriaModalProps {
  story: MinorStory;
  storyTypes: MinorStoryType[];
  onClose: () => void;
  onStoryChanged: (storyId: number, changes: StoryChanges) => void;
}

export function PresentationCriteriaModal({
  story,
  storyTypes,
  onClose,
  onStoryChanged,
}: PresentationCriteriaModalProps) {
  const { error, report, clear } = useActionError();
  const storyColor = getStoryTypeDetails(story.storyTypeCode, storyTypes).color;

  const setCompleted = (criterionId: number, isCompleted: boolean) =>
    onStoryChanged(story.id, (current) => ({
      criteria: current.criteria?.map((criterion) => (criterion.id === criterionId ? { ...criterion, isCompleted } : criterion)),
    }));

  async function handleToggle(criterionId: number, isCompleted: boolean) {
    clear();
    setCompleted(criterionId, isCompleted);
    try {
      await api.minor.stories.toggleCriterion(criterionId, isCompleted);
    } catch (err) {
      setCompleted(criterionId, !isCompleted);
      report(err, "minor.actionFailed");
    }
  }

  return (
    <ModalOverlay
      open
      dark
      onClose={onClose}
      label={story.title}
      className="z-[120]"
      backdropClassName="z-[120] bg-black/85"
      popupClassName="w-full max-w-3xl"
    >
      <div
        className="bg-zinc-900 border border-zinc-800 rounded-2xl p-5 sm:p-7 max-w-3xl w-full max-h-[85vh] flex flex-col shadow-2xl space-y-5"
      >
        <div className="flex items-start justify-between gap-4 border-b border-white/10 pb-4">
          <div className="space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <StoryTypeBadge
                code={story.storyTypeCode}
                storyTypes={storyTypes}
                fullNameOnly
                size="sm"
              />
              {story.storyNumber && (
                <span
                  className="text-xs font-mono font-bold px-2 py-0.5 rounded border"
                  style={{
                    borderColor: `${storyColor}40`,
                    backgroundColor: `${storyColor}15`,
                    color: storyColor,
                  }}
                >
                  {story.storyNumber}
                </span>
              )}
              <span
                className={`text-[10px] font-semibold uppercase px-2 py-0.5 rounded ${
                  story.status === "done"
                    ? "bg-emerald-500/15 text-emerald-400 border border-emerald-500/30"
                    : "bg-zinc-800 text-zinc-300 border border-white/10"
                }`}
              >
                {story.status === "done"
                  ? t("Voltooid")
                  : story.status === "in_progress"
                  ? t("Bezig")
                  : t("To Do")}
              </span>
            </div>

            <h3 className="text-base sm:text-xl font-bold text-white tracking-tight leading-snug">
              {story.title}
            </h3>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="size-11 flex items-center justify-center rounded-lg border border-white/10 bg-zinc-900/80 text-zinc-400 hover:text-white hover:bg-zinc-800 hover:border-white/20 transition-all cursor-pointer shrink-0"
            title={t("Sluiten (ESC)")}
            aria-label={t("Sluiten")}
          >
            <X className="size-4" />
          </button>
        </div>

        {story.iWant && (
          <div className="text-xs sm:text-sm text-zinc-300 italic bg-zinc-950/70 p-3 rounded-xl border border-white/5">
            {story.asA && t("Als {rol} ", { rol: story.asA })}{t("wil ik")} {story.iWant}
            {story.soThat && ` ${t("zodat {doel}", { doel: story.soThat })}`}.
          </div>
        )}

        <InlineAlert>{error}</InlineAlert>

        <div className="flex-1 overflow-y-auto pr-1 space-y-6">
          {CRITERION_TYPES.map((type) => {
            const criteria = criteriaOf(story, type);
            const Icon = type === "acceptance" ? ListChecks : ShieldCheck;
            return (
              <div key={type} className="space-y-3 rounded-xl border border-white/10 bg-zinc-950/90 p-4 shadow-sm sm:p-5">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Icon className="size-4.5" style={{ color: storyColor }} />
                    <h4 className="text-sm font-bold text-white sm:text-base">{t(CRITERIA_TITLE[type])}</h4>
                  </div>
                  <span
                    className="rounded-full px-2.5 py-0.5 font-mono text-xs font-bold"
                    style={{
                      backgroundColor: `${storyColor}20`,
                      color: readableTypeColor(storyColor),
                      border: `1px solid ${storyColor}40`,
                    }}
                  >
                    {criteria.filter((criterion) => criterion.isCompleted).length} / {criteria.length} {t("voltooid")}
                  </span>
                </div>
                <CriteriaList criteria={criteria} onToggle={handleToggle} accent={readableTypeColor(storyColor)} />
              </div>
            );
          })}
        </div>

        <div className="pt-3 border-t border-white/10 flex items-center justify-between text-xs text-zinc-400">
          <div className="flex items-center gap-1.5">
            <CheckCircle2 className="size-3.5 text-emerald-400" />
            <span>{t("Klik op een criterium om deze live af te vinken.")}</span>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="min-h-11 px-4 py-2 rounded-xl bg-zinc-800 hover:bg-zinc-700 text-white font-medium transition-colors cursor-pointer"
          >
            {t("Sluiten")}
          </button>
        </div>
      </div>
    </ModalOverlay>
  );
}
