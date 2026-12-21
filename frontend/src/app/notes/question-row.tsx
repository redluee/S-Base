"use client";

import { History, Link2, Pencil } from "lucide-react";
import { type FormEvent, useState } from "react";
import type { NotesItemOf, QuestionState } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { DeliverableSheet } from "./deliverable-sheet";
import { nowMs } from "./action-helpers";
import { previousWordings, type Wording } from "./question-history";
import { useStore } from "./store-context";
import { focusRing } from "./ui";

type Question = NotesItemOf<"question">;

const button = `min-h-11 rounded-lg px-3 text-xs hover:bg-foreground/[0.08] ${focusRing}`;
const icon = `grid size-11 place-items-center rounded-lg text-muted-foreground hover:bg-foreground/[0.08] ${focusRing}`;

export function QuestionRow({ question, onState }: { question: Question; onState: (q: Question, s: QuestionState) => void }) {
  const store = useStore();
  const [linking, setLinking] = useState(false);
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState(question.data.text);
  const [history, setHistory] = useState<Wording[] | "loading" | "failed" | null>(null);

  const save = (e: FormEvent) => {
    e.preventDefault();
    const text = draft.trim();
    if (text && text !== question.data.text) {
      store.update(question, { data: { text, lastTouched: nowMs() } });
      setHistory(null);
    }
    setEditing(false);
  };

  const toggleHistory = () => {
    if (history !== null) return setHistory(null);
    setHistory("loading");
    store.versions(question.id).then(
      (versions) => setHistory(previousWordings(versions, question.data.text)),
      () => setHistory("failed"),
    );
  };

  return (
    <li className="rounded-xl bg-card pl-3 text-sm">
      {editing ? (
        <form onSubmit={save} className="flex flex-wrap items-center gap-2 py-1 pr-1">
          <input
            autoFocus
            aria-label={t("notes.questions.rewordLabel")}
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            onKeyDown={(e) => e.key === "Escape" && setEditing(false)}
            className="min-h-11 min-w-0 flex-1 rounded-lg bg-background px-3 text-sm"
          />
          <button type="button" className={`${button} text-muted-foreground`} onClick={() => setEditing(false)}>
            {t("notes.questions.cancel")}
          </button>
          <button type="submit" className={`${button} text-brand`}>
            {t("notes.questions.save")}
          </button>
        </form>
      ) : (
        <div className="flex flex-wrap items-center gap-x-1">
          <span className="min-w-0 flex-1 py-2">{question.data.text}</span>
          <button
            type="button"
            aria-label={t("notes.questions.reword")}
            title={t("notes.questions.reword")}
            className={icon}
            onClick={() => {
              setDraft(question.data.text);
              setEditing(true);
            }}
          >
            <Pencil className="size-4" aria-hidden="true" />
          </button>
          {question.data.projectId ? (
            <button
              type="button"
              aria-label={t("notes.questions.deliverable")}
              title={t("notes.questions.deliverable")}
              aria-pressed={Boolean(question.data.deliverableId)}
              className={`${icon} ${question.data.deliverableId ? "text-brand" : ""}`}
              onClick={() => setLinking(true)}
            >
              <Link2 className="size-4" aria-hidden="true" />
            </button>
          ) : null}
          <button
            type="button"
            aria-label={t("notes.questions.history")}
            title={t("notes.questions.history")}
            aria-expanded={history !== null}
            className={icon}
            onClick={toggleHistory}
          >
            <History className="size-4" aria-hidden="true" />
          </button>
          <button type="button" className={`${button} text-brand`} onClick={() => onState(question, "answered")}>
            {t("notes.questions.answered")}
          </button>
          <button type="button" className={`${button} text-muted-foreground`} onClick={() => onState(question, "dropped")}>
            {t("notes.questions.dropped")}
          </button>
        </div>
      )}
      {history !== null && !editing ? (
        <div className="pr-3 pb-2 text-xs text-muted-foreground">
          <p className="font-medium">{t("notes.questions.history")}</p>
          {history === "loading" ? <p>{t("notes.loading")}</p> : null}
          {history === "failed" ? <p>{t("notes.questions.historyFailed")}</p> : null}
          {Array.isArray(history) && history.length === 0 ? <p>{t("notes.questions.historyEmpty")}</p> : null}
          {Array.isArray(history) ? (
            <ul className="mt-1 flex flex-col gap-1">
              {history.map((w) => (
                <li key={`${w.at}-${w.text}`}>
                  <span className="tabular-nums">{new Date(w.at).toLocaleDateString("nl-NL")}</span> · {w.text}
                </li>
              ))}
            </ul>
          ) : null}
        </div>
      ) : null}
      {linking && question.data.projectId ? (
        <DeliverableSheet
          projectId={question.data.projectId}
          value={question.data.deliverableId}
          onChange={(deliverableId) => store.update(question, { data: { deliverableId } })}
          onClose={() => setLinking(false)}
        />
      ) : null}
    </li>
  );
}
