"use client";

import type { NotesGsdCategoryChoice } from "@backend/types/notes";
import type { NotesImportResult } from "@backend/types/notes-import";
import { NOTES_CONTEXTS, type NotesContext } from "@backend/shared/notes";
import Link from "next/link";
import { useState } from "react";
import { notesApi } from "@/lib/api/notes";
import { apiErrorMessage } from "@/lib/api/core";
import { t } from "@/lib/lang";
import { ReportView } from "./report-view";

const button =
  "min-h-11 rounded-full bg-muted px-5 text-sm motion-safe:transition-colors hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50";
const primary =
  "min-h-11 rounded-full bg-brand px-5 text-sm text-zinc-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-50";
const select = "min-h-11 rounded-xl bg-muted px-3 text-sm";

function GsdSection() {
  const [choices, setChoices] = useState<(NotesGsdCategoryChoice & { label: string })[]>([]);
  const [report, setReport] = useState<NotesImportResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run<T>(action: () => Promise<T>): Promise<T | null> {
    setBusy(true);
    setError(null);
    try {
      return await action();
    } catch (err) {
      setError(apiErrorMessage(err, "notes.import.error"));
      return null;
    } finally {
      setBusy(false);
    }
  }

  async function loadProposals() {
    const result = await run(() => notesApi.importGsd([], true));
    if (!result) return;
    setReport(result);
    setChoices(
      result.mappings
        .filter((m) => m.sourceId.startsWith("gsd:category:"))
        .map((m) => {
          const [target, context] = m.targetLabel.split(":");
          return {
            categoryId: Number(m.sourceId.split(":")[2]),
            target: target === "context" ? "context" : "project",
            context: (context || null) as NotesContext | null,
            label: m.sourceLabel,
          };
        }),
    );
  }

  const payload = () => choices.map((c) => ({ categoryId: c.categoryId, target: c.target, context: c.context }));
  const update = (id: number, patch: Partial<NotesGsdCategoryChoice>) =>
    setChoices((all) => all.map((c) => (c.categoryId === id ? { ...c, ...patch } : c)));

  return (
    <section className="rounded-2xl bg-card p-5">
      <h2 className="font-display text-xl">{t("notes.import.gsdTitle")}</h2>
      <p className="mt-1 text-sm text-muted-foreground">{t("notes.import.gsdIntro")}</p>
      <div className="mt-4 flex flex-wrap gap-2">
        <button type="button" className={button} disabled={busy} onClick={loadProposals}>
          {t("notes.import.loadProposals")}
        </button>
      </div>
      {choices.length > 0 && (
        <div className="mt-4 space-y-2">
          <h3 className="text-sm font-medium">{t("notes.import.categories")}</h3>
          {choices.map((choice) => (
            <div key={choice.categoryId} className="flex flex-wrap items-center gap-2">
              <span className="min-w-32 flex-1 text-sm">{choice.label}</span>
              <select
                className={select}
                value={choice.target}
                aria-label={choice.label}
                onChange={(e) => update(choice.categoryId, { target: e.target.value === "context" ? "context" : "project" })}
              >
                <option value="context">{t("notes.import.targetContext")}</option>
                <option value="project">{t("notes.import.targetProject")}</option>
              </select>
              <select
                className={select}
                value={choice.context ?? "private"}
                aria-label={t("notes.import.context")}
                onChange={(e) => update(choice.categoryId, { context: e.target.value as NotesContext })}
              >
                {NOTES_CONTEXTS.map((c) => (
                  <option key={c} value={c}>
                    {t(`notes.context.${c}`)}
                  </option>
                ))}
              </select>
            </div>
          ))}
          <div className="flex flex-wrap gap-2 pt-2">
            <button
              type="button"
              className={button}
              disabled={busy}
              onClick={async () => {
                const result = await run(() => notesApi.importGsd(payload(), true));
                if (result) setReport(result);
              }}
            >
              {t("notes.import.dryRun")}
            </button>
            <button
              type="button"
              className={primary}
              disabled={busy}
              onClick={async () => {
                const result = await run(() => notesApi.importGsd(payload(), false));
                if (result) setReport(result);
              }}
            >
              {t("notes.import.confirm")}
            </button>
          </div>
        </div>
      )}
      {error && (
        <p role="alert" className="mt-3 text-sm text-red-400">
          {error}
        </p>
      )}
      {report && <ReportView report={report} />}
    </section>
  );
}

function ObsidianSection() {
  const [file, setFile] = useState<File | null>(null);
  const [report, setReport] = useState<NotesImportResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function run(dryRun: boolean) {
    if (!file) return;
    setBusy(true);
    setError(null);
    try {
      setReport(await notesApi.importObsidian(file, dryRun));
    } catch (err) {
      setError(apiErrorMessage(err, "notes.import.error"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="rounded-2xl bg-card p-5">
      <h2 className="font-display text-xl">{t("notes.import.obsidianTitle")}</h2>
      <p className="mt-1 text-sm text-muted-foreground">{t("notes.import.obsidianIntro")}</p>
      <div className="mt-4 flex flex-wrap items-center gap-2">
        <label className={`${button} inline-flex cursor-pointer items-center`}>
          {t("notes.import.chooseZip")}
          <input
            type="file"
            accept=".zip,application/zip"
            className="sr-only"
            onChange={(e) => {
              setFile(e.target.files?.[0] ?? null);
              setReport(null);
            }}
          />
        </label>
        <span className="text-sm text-muted-foreground">{file?.name ?? t("notes.import.noFile")}</span>
      </div>
      <div className="mt-3 flex flex-wrap gap-2">
        <button type="button" className={button} disabled={busy || !file} onClick={() => run(true)}>
          {busy ? t("notes.import.running") : t("notes.import.dryRun")}
        </button>
        <button
          type="button"
          className={primary}
          disabled={busy || !file || !report?.dryRun}
          onClick={() => run(false)}
        >
          {t("notes.import.confirm")}
        </button>
      </div>
      {error && (
        <p role="alert" className="mt-3 text-sm text-red-400">
          {error}
        </p>
      )}
      {report && <ReportView report={report} />}
    </section>
  );
}

export function NotesImportClient() {
  return (
    <div className="mx-auto max-w-4xl space-y-6 px-4 py-6">
      <Link href="/notes" className="inline-flex min-h-11 items-center text-sm text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand">
        {t("notes.import.back")}
      </Link>
      <h1 className="font-display text-2xl">{t("notes.import.title")}</h1>
      <p className="text-sm text-muted-foreground">{t("notes.import.intro")}</p>
      <GsdSection />
      <ObsidianSection />
    </div>
  );
}
