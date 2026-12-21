"use client";

import { useMemo, useState } from "react";
import { t } from "@/lib/lang";
import { nowMs } from "./action-helpers";
import { markHandled, parseStandup, pendingProposals, proposeStandup, STANDUP_SECTIONS, type StandupProposal, type StandupSection, standupMarkdown, updateStandup } from "./standup-helpers";
import { useStore } from "./store-context";
import { copyForAi, focusRing, SectionTitle, type ToastState } from "./ui";

const headings = () => ({
  did: t("notes.standup.did"),
  will: t("notes.standup.will"),
  stuck: t("notes.standup.stuck"),
  solve: t("notes.standup.solve"),
});

const btn = `min-h-11 rounded-lg bg-foreground/[0.08] px-3 text-sm ${focusRing}`;

export function StandupPanel({
  title,
  summary,
  projectId,
  handled,
  onChange,
  onToast,
}: {
  title: string;
  summary: string;
  projectId: string | null;
  handled: readonly string[] | undefined;
  onChange: (patch: { summary?: string; handledProposals?: string[] }) => void;
  onToast: (toast: ToastState) => void;
}) {
  const store = useStore();
  const [now] = useState(nowMs);
  const [edits, setEdits] = useState<Record<string, string>>({});
  const [custom, setCustom] = useState<Record<StandupSection, string>>({ did: "", will: "", stuck: "", solve: "" });
  const lines = useMemo(() => parseStandup(summary, headings()), [summary]);
  const proposals = useMemo(() => proposeStandup(store.items.values(), now, projectId), [store.items, now, projectId]);
  const pending = pendingProposals(proposals, handled, lines);

  const commit = (next: typeof lines) => onChange({ summary: updateStandup(summary, next, headings()) });
  const addLine = (section: StandupSection, text: string) => {
    const clean = text.trim();
    if (clean) commit({ ...lines, [section]: [...lines[section], clean] });
  };
  const accept = (p: StandupProposal) => {
    const clean = (edits[p.key] ?? p.text).trim();
    onChange({
      ...(clean ? { summary: updateStandup(summary, { ...lines, [p.section]: [...lines[p.section], clean] }, headings()) } : {}),
      handledProposals: markHandled(handled, p.key),
    });
  };
  const drop = (p: StandupProposal) => onChange({ handledProposals: markHandled(handled, p.key) });
  const remove = (section: StandupSection, index: number) =>
    commit({ ...lines, [section]: lines[section].filter((_, i) => i !== index) });
  const copy = () => void copyForAi(standupMarkdown(title || t("notes.standup.title"), summary), () => onToast({ message: t("notes.standup.copied") }));

  return (
    <section className="flex flex-col gap-4 rounded-xl bg-card p-4">
      <div className="flex items-center gap-2">
        <h2 className="flex-1 font-display text-base">{t("notes.standup.title")}</h2>
        <button type="button" onClick={copy} className={btn}>
          {t("notes.standup.copy")}
        </button>
      </div>
      {pending.length > 0 ? (
        <div>
          <SectionTitle>{t("notes.standup.proposals")}</SectionTitle>
          <ul className="flex flex-col gap-2">
            {pending.map((p) => (
              <li key={p.key} className="flex flex-col gap-2 rounded-lg bg-foreground/[0.04] p-2">
                <span className="text-xs text-muted-foreground">{t(`notes.standup.${p.section}`)}</span>
                <input
                  value={edits[p.key] ?? p.text}
                  onChange={(e) => setEdits((s) => ({ ...s, [p.key]: e.target.value }))}
                  aria-label={t("notes.standup.edit")}
                  className="min-h-11 rounded-lg border border-border bg-card px-3 text-sm"
                />
                <div className="flex gap-2">
                  <button type="button" onClick={() => accept(p)} className={`${btn} text-brand`}>
                    {t("notes.standup.accept")}
                  </button>
                  <button type="button" onClick={() => drop(p)} className={`${btn} text-muted-foreground`}>
                    {t("notes.standup.drop")}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </div>
      ) : (
        <p className="text-sm text-muted-foreground">{t("notes.standup.empty")}</p>
      )}
      {STANDUP_SECTIONS.map((section) => (
        <div key={section}>
          <SectionTitle>{t(`notes.standup.${section}`)}</SectionTitle>
          <ul className="flex flex-col gap-1">
            {lines[section].map((line, index) => (
              <li key={`${line}-${index}`} className="flex items-center gap-2 text-sm">
                <span className="min-w-0 flex-1">{line}</span>
                <button type="button" onClick={() => remove(section, index)} className="min-h-11 px-2 text-xs text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
                  {t("notes.standup.remove")}
                </button>
              </li>
            ))}
          </ul>
          <form
            className="mt-1 flex gap-2"
            onSubmit={(e) => {
              e.preventDefault();
              addLine(section, custom[section]);
              setCustom((s) => ({ ...s, [section]: "" }));
            }}
          >
            <input
              value={custom[section]}
              onChange={(e) => setCustom((s) => ({ ...s, [section]: e.target.value }))}
              placeholder={t("notes.standup.addLine")}
              aria-label={t("notes.standup.addLine")}
              className="min-h-11 min-w-0 flex-1 rounded-lg border border-border bg-card px-3 text-sm"
            />
            <button type="submit" className={btn}>
              {t("notes.meeting.add")}
            </button>
          </form>
        </div>
      ))}
    </section>
  );
}

