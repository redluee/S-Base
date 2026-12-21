"use client";

import { ChevronDown, ChevronRight } from "lucide-react";
import { useMemo, useState } from "react";
import type { NotesItemOf, QuestionState } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { nowMs, projectQuestions } from "./action-helpers";
import { QuestionRow } from "./question-row";
import { useStore } from "./store-context";
import { SectionTitle, type ToastState } from "./ui";

type Question = NotesItemOf<"question">;

export function ProjectQuestions({ projectId, onToast }: { projectId: string; onToast: (toast: ToastState) => void }) {
  const store = useStore();
  const [showQuiet, setShowQuiet] = useState(false);
  const { open, quiet } = useMemo(() => projectQuestions(store.items.values(), projectId, nowMs()), [store.items, projectId]);

  const setState = (question: Question, state: QuestionState) => {
    const previous = question.data;
    store.update(question, { data: { state, lastTouched: nowMs() } });
    if (state === "open") return;
    onToast({
      message: t(state === "answered" ? "notes.questions.answeredToast" : "notes.questions.droppedToast"),
      undo: () => store.update(question, { data: { state: previous.state, lastTouched: previous.lastTouched } }),
    });
  };

  const row = (question: Question) => <QuestionRow key={question.id} question={question} onState={setState} />;

  return (
    <section>
      <SectionTitle>{t("notes.questions.title")}</SectionTitle>
      {open.length === 0 && quiet.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.questions.empty")}</p> : null}
      <ul className="flex flex-col gap-1">{open.map(row)}</ul>
      {quiet.length > 0 ? (
        <div className="mt-2">
          <button
            type="button"
            aria-expanded={showQuiet}
            onClick={() => setShowQuiet((v) => !v)}
            className="inline-flex min-h-11 items-center gap-1 text-xs text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
          >
            {showQuiet ? <ChevronDown className="size-4" aria-hidden="true" /> : <ChevronRight className="size-4" aria-hidden="true" />}
            {t("notes.questions.quiet", { count: String(quiet.length) })}
          </button>
          {showQuiet ? <ul className="flex flex-col gap-1">{quiet.map(row)}</ul> : null}
        </div>
      ) : null}
    </section>
  );
}
