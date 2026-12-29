"use client";

import { api } from "@/lib/api";
import { useCallback, useState, type SetStateAction } from "react";
import type { MinorSprintFull, MinorSelfEvaluation, MinorTeacherAssessment } from "@/lib/api";
import { draftArgumentation, noStoriesArgumentation } from "@backend/shared/minor";
import { today } from "@backend/shared/dates";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { t } from "@/lib/lang";
import { draftOf, mergeServerSprint, type ReflectionDraft, type SprintDraft } from "./sprint-draft";

export function useSprintData(initialSprint: MinorSprintFull, report: (err: unknown, fallbackKey: string) => void) {
  const { confirm, dialog: confirmDialog } = useConfirm();
  const [draft, setDraft] = useState<SprintDraft>(() => draftOf(initialSprint));
  const [source, setSource] = useState(initialSprint);
  if (source !== initialSprint) {
    setSource(initialSprint);
    setDraft(mergeServerSprint(draft, initialSprint));
  }
  const { sprint, selfEvals, teacherAssessments, reflection } = draft;
  const sprintId = initialSprint.id;

  const setSprint = useCallback((action: SetStateAction<MinorSprintFull>) => {
    setDraft((prev) => ({ ...prev, sprint: typeof action === "function" ? action(prev.sprint) : action }));
  }, []);
  const setSelfEvals = useCallback((update: (prev: MinorSelfEvaluation[]) => MinorSelfEvaluation[]) => {
    setDraft((prev) => ({ ...prev, selfEvals: update(prev.selfEvals) }));
  }, []);
  const setTeacherAssessments = useCallback((update: (prev: MinorTeacherAssessment[]) => MinorTeacherAssessment[]) => {
    setDraft((prev) => ({ ...prev, teacherAssessments: update(prev.teacherAssessments) }));
  }, []);
  const setReflection = useCallback((patch: Partial<ReflectionDraft>) => {
    setDraft((prev) => ({ ...prev, reflection: { ...prev.reflection, ...patch } }));
  }, []);

  const [fbDate, setFbDate] = useState(today());
  const [fbFromWhom, setFbFromWhom] = useState("");
  const [fbText, setFbText] = useState("");
  const [fbAction, setFbAction] = useState("");
  const [addingFeedback, setAddingFeedback] = useState(false);

  const [savingEvals, setSavingEvals] = useState(false);
  const [evalSaveSuccess, setEvalSaveSuccess] = useState(false);

  const [savingReflection, setSavingReflection] = useState(false);
  const [refSaveSuccess, setRefSaveSuccess] = useState(false);

  const reloadSprint = useCallback(async () => {
    try {
      const updated = await api.minor.sprints.get(sprintId);
      setDraft((prev) => mergeServerSprint(prev, updated));
    } catch (err) {
      report(err, "minor.actionFailed");
    }
  }, [sprintId, report]);

  async function handleAddFeedback(e: React.FormEvent) {
    e.preventDefault();
    if (!fbFromWhom.trim() || !fbText.trim() || !fbAction.trim()) return;
    setAddingFeedback(true);
    try {
      await api.minor.sprints.feedback.create(sprint.id, {
        date: fbDate,
        fromWhom: fbFromWhom.trim(),
        feedback: fbText.trim(),
        action: fbAction.trim(),
      });
      setFbFromWhom("");
      setFbText("");
      setFbAction("");
      await reloadSprint();
    } catch (err) {
      report(err, "minor.actionFailed");
    } finally {
      setAddingFeedback(false);
    }
  }

  async function handleDeleteFeedback(id: number) {
    if (!(await confirm(t("minor.feedbackDeleteConfirm")))) return;
    try {
      await api.minor.sprints.feedback.delete(id);
      await reloadSprint();
    } catch (err) {
      report(err, "minor.actionFailed");
    }
  }

  async function handleAutoPopulateEvals() {
    try {
      await api.minor.sprints.autoSelfEvaluations(sprint.id);
      await reloadSprint();
    } catch (err) {
      report(err, "minor.actionFailed");
    }
  }

  function handlePopulateSingleLuEvidence(luNum: number) {
    const generated = draftArgumentation(luNum, sprint.stories) ?? noStoriesArgumentation(luNum);
    const isRealized = sprint.stories.some((s) => s.status === "done" && s.learningOutcomes.includes(luNum));

    setSelfEvals((prev) =>
      prev.map((item) => {
        if (item.learningOutcome === luNum) {
          const currentArg = (item.argumentation || "").trim();
          const newArg = currentArg && currentArg !== noStoriesArgumentation(luNum)
            ? `${currentArg}\n\n${generated}`
            : generated;
          return {
            ...item,
            level: isRealized ? "V" : item.level,
            argumentation: newArg,
          };
        }
        return item;
      })
    );
  }

  function handleAppendEvidenceToLu(luNum: number, ev: { type: string; title: string; url: string }) {
    const textToAppend = `- Bewijs (${ev.type}): ${ev.title} (${ev.url})`;
    setSelfEvals((prev) =>
      prev.map((item) => {
        if (item.learningOutcome === luNum) {
          const current = (item.argumentation || "").trim();
          const newArg = current ? `${current}\n${textToAppend}` : textToAppend;
          return {
            ...item,
            argumentation: newArg,
          };
        }
        return item;
      })
    );
  }

  async function handleSaveEvalsAndAssessments() {
    setSavingEvals(true);
    try {
      await api.minor.sprints.saveSelfEvaluations(
        sprint.id,
        selfEvals.map((e) => ({
          learningOutcome: e.learningOutcome,
          level: e.level,
          argumentation: e.argumentation || "",
        }))
      );
      await api.minor.sprints.saveTeacherAssessments(
        sprint.id,
        teacherAssessments.map((a) => ({
          learningOutcome: a.learningOutcome,
          assessment: a.assessment,
          notes: a.notes || "",
        }))
      );
      setEvalSaveSuccess(true);
      setTimeout(() => setEvalSaveSuccess(false), 3000);
      await reloadSprint();
    } catch (err) {
      report(err, "minor.actionFailed");
    } finally {
      setSavingEvals(false);
    }
  }

  async function handleSaveReflection(e?: React.FormEvent) {
    if (e) e.preventDefault();
    setSavingReflection(true);
    try {
      await Promise.all([
        api.minor.sprints.saveReflection(sprint.id, reflection),
        api.minor.sprints.saveTeacherAssessments(
          sprint.id,
          teacherAssessments.map((a) => ({
            learningOutcome: a.learningOutcome,
            assessment: a.assessment,
            notes: a.notes || "",
          }))
        ),
      ]);
      setRefSaveSuccess(true);
      setTimeout(() => setRefSaveSuccess(false), 3000);
      await reloadSprint();
    } catch (err) {
      report(err, "minor.actionFailed");
    } finally {
      setSavingReflection(false);
    }
  }

  function getCurrentFullSprint(): MinorSprintFull {
    return {
      ...sprint,
      selfEvaluations: selfEvals,
      teacherAssessments: teacherAssessments,
      reflection: {
        ...(sprint.reflection ?? {
          id: 0,
          sprintId: sprint.id,
          createdAt: "",
          updatedAt: new Date().toISOString(),
        }),
        ...reflection,
      },
    };
  }

  return {
    sprint,
    setSprint,
    fbDate,
    setFbDate,
    fbFromWhom,
    setFbFromWhom,
    fbText,
    setFbText,
    fbAction,
    setFbAction,
    addingFeedback,
    selfEvals,
    setSelfEvals,
    teacherAssessments,
    setTeacherAssessments,
    savingEvals,
    evalSaveSuccess,
    reflection,
    setReflection,
    savingReflection,
    refSaveSuccess,
    reloadSprint,
    handleAddFeedback,
    handleDeleteFeedback,
    confirmDialog,
    handleAutoPopulateEvals,
    handlePopulateSingleLuEvidence,
    handleAppendEvidenceToLu,
    handleSaveEvalsAndAssessments,
    handleSaveReflection,
    getCurrentFullSprint,
  };
}
