"use client";

import { CRITERION_TYPES, type StoryStatus } from "@backend/shared/minor";
import type { ReactNode } from "react";
import { ExternalLink, CheckSquare, Sparkles, X } from "lucide-react";
import { t } from "@/lib/lang";
import { toExternalHref } from "@/lib/uri";
import { StoryTypeBadge } from "@/app/minor/story-type-badge";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import type { MinorStory, MinorStoryType } from "@/lib/api";
import { CRITERIA_TITLE, CriteriaList, criteriaOf } from "@/app/minor/criteria-list";
import { learningOutcomeShort } from "@/app/minor/learning-outcomes";

interface StoryViewModalProps {
  storyTypes: MinorStoryType[];
  viewingStory: MinorStory;
  handleToggleCriterion: (criterionId: number, isCompleted: boolean) => void;
  handleStatusChange: (storyId: number, newStatus: StoryStatus) => void;
  onClose: () => void;
  headerExtra?: ReactNode;
  beforeNarrative?: ReactNode;
  footer: ReactNode;
}

export function StoryViewModal({
  storyTypes,
  viewingStory,
  handleToggleCriterion,
  handleStatusChange,
  onClose,
  headerExtra,
  beforeNarrative,
  footer,
}: StoryViewModalProps) {
  return (
      <ModalOverlay
        open
        onClose={() => onClose()}
        label={viewingStory.storyNumber ? `${t("Story")} ${viewingStory.storyNumber}` : t("Story details")}
        popupClassName="max-sm:w-full"
        className="p-3 sm:p-4 overflow-y-auto"
      >
        <div className="bg-zinc-900 border border-zinc-800 rounded-2xl p-4 sm:p-7 max-w-3xl w-full space-y-4 sm:space-y-5 shadow-2xl my-4 sm:my-8 max-h-[calc(100dvh-2rem)] overflow-y-auto">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <StoryTypeBadge code={viewingStory.storyTypeCode} storyTypes={storyTypes} showName hideNameOnMobile size="md" />
              {viewingStory.storyNumber && (
                <span className="text-xs sm:text-sm font-mono font-bold text-zinc-300 bg-zinc-950 px-2.5 py-1 rounded-lg border border-white/5">
                  {viewingStory.storyNumber}
                </span>
              )}
            </div>
            <div className="flex items-center gap-2">
              {headerExtra}
              <button
                type="button"
                onClick={() => onClose()}
                className="max-sm:size-11 size-8 flex items-center justify-center rounded-lg border border-white/10 bg-zinc-900/80 text-zinc-400 hover:text-white hover:bg-zinc-800 hover:border-white/20 transition-all cursor-pointer shrink-0"
                title={t("Sluiten")}
                aria-label={t("Sluiten")}
              >
                <X className="size-4" />
              </button>
            </div>
          </div>

          <div className="space-y-5 text-sm">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 p-4 sm:p-5 rounded-xl bg-zinc-950 border border-white/5">
              <div className="min-w-0 flex-1">
                <h3 className="text-lg sm:text-xl font-bold text-white tracking-tight break-words">
                  {viewingStory.title}
                </h3>
              </div>

              <div className="flex items-center gap-2 shrink-0">
                <span className="text-zinc-400 text-xs font-medium">{t("Status")}:</span>
                <select
                  aria-label={t("Status")}
                  value={viewingStory.status}
                  onChange={(e) => handleStatusChange(viewingStory.id, e.target.value as StoryStatus)}
                  className={`text-xs font-semibold uppercase px-3 py-1.5 rounded-lg border cursor-pointer ${
                    viewingStory.status === "done"
                      ? "bg-emerald-500/10 border-emerald-500/30 text-emerald-400"
                      : viewingStory.status === "in_progress"
                      ? "bg-amber-500/10 border-amber-500/30 text-amber-400"
                      : "bg-zinc-900 border-white/10 text-zinc-300"
                  }`}
                >
                  <option value="todo">{t("To Do")}</option>
                  <option value="in_progress">{t("Bezig")}</option>
                  <option value="done">{t("Voltooid")}</option>
                </select>
              </div>
            </div>

            {beforeNarrative}

            {/* Template: Als / Wil ik / Zodat */}
            {(viewingStory.asA || viewingStory.iWant || viewingStory.soThat) && (
              <div className="space-y-2.5 p-4 sm:p-5 rounded-xl bg-zinc-950 border border-white/5">
                <div className="flex items-center gap-2 font-bold text-zinc-200 text-sm">
                  <Sparkles className="size-4 text-brand" />
                  <span>{t("User Story Template")}</span>
                </div>
                <div className="space-y-2 text-sm text-zinc-200 leading-relaxed">
                  <p className="break-words">
                    <span className="text-zinc-400 font-semibold">{t("Als [rol]")}: </span>
                    {viewingStory.asA || "-"}
                  </p>
                  <p className="break-words">
                    <span className="text-zinc-400 font-semibold">{t("wil ik [wens]")}: </span>
                    {viewingStory.iWant || "-"}
                  </p>
                  <p className="break-words">
                    <span className="text-zinc-400 font-semibold">{t("zodat [doel]")}: </span>
                    {viewingStory.soThat || "-"}
                  </p>
                </div>
              </div>
            )}

            {/* Learning Outcomes */}
            {viewingStory.learningOutcomes && viewingStory.learningOutcomes.length > 0 && (
              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-zinc-400 mb-2">
                  {t("Gekoppelde Leeruitkomsten")}
                </label>
                <div className="flex flex-wrap gap-2">
                  {viewingStory.learningOutcomes.map((lu) => (
                    <span
                      key={lu}
                      className="px-3 py-1.5 rounded-lg border border-brand/30 bg-brand/10 text-brand text-xs sm:text-sm font-semibold flex items-center gap-1.5"
                    >
                      <CheckSquare className="size-4" />
                      <span>
                        LU {lu}
                        {learningOutcomeShort(lu) && (
                          <span className="text-brand/80 light:text-brand font-normal ml-1">
                            · {learningOutcomeShort(lu)}
                          </span>
                        )}
                      </span>
                    </span>
                  ))}
                </div>
              </div>
            )}

            <div className="space-y-4">
              {CRITERION_TYPES.map((type) => {
                const criteria = criteriaOf(viewingStory, type);
                return (
                  <div key={type} className="space-y-3 rounded-xl border border-white/5 bg-zinc-950 p-4 sm:p-5">
                    <div className="flex items-center justify-between">
                      <span className="text-sm font-bold text-zinc-100">{t(CRITERIA_TITLE[type])}</span>
                      <span className="rounded bg-zinc-900 px-2 py-0.5 font-mono text-xs font-medium text-zinc-400">
                        {criteria.filter((criterion) => criterion.isCompleted).length}/{criteria.length}
                      </span>
                    </div>
                    <CriteriaList criteria={criteria} onToggle={handleToggleCriterion} />
                  </div>
                );
              })}
            </div>

            {viewingStory.evidence && viewingStory.evidence.length > 0 && (
              <div className="space-y-2.5 p-4 rounded-xl bg-zinc-950 border border-white/5">
                <span className="font-bold text-zinc-200 text-sm">{t("Bewijsstukken & resultaten")}</span>
                <div className="flex flex-wrap gap-2 pt-1">
                  {viewingStory.evidence.map((ev) => (
                    <a
                      key={ev.id}
                      href={toExternalHref(ev.url)}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="max-sm:min-h-11 inline-flex items-center gap-2 px-3.5 py-2 rounded-lg bg-zinc-900 border border-white/10 text-sky-400 hover:text-sky-300 hover:border-sky-500/40 text-xs sm:text-sm font-medium transition-all cursor-pointer"
                    >
                      <ExternalLink className="size-3.5 shrink-0" />
                      <span className="break-all">
                        ({ev.type}) {ev.title}
                      </span>
                    </a>
                  ))}
                </div>
              </div>
            )}

            {footer}
          </div>
        </div>
      </ModalOverlay>
  );
}
