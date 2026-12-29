"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { api, apiErrorMessage } from "@/lib/api";
import { t } from "@/lib/lang";
import { Button } from "@/components/ui/button";
import { formatNumberNl } from "@/app/workouts/number-input";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { Download, Upload, X, AlertCircle, CheckCircle2 } from "lucide-react";
import { formatClock } from "@/app/workouts/duration";
import { parseTemplateJson } from "@/app/workouts/templates/template-json";

export function WorkoutImportModal() {
  const router = useRouter();
  const [isOpen, setIsOpen] = useState(false);
  const [jsonText, setJsonText] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [isImporting, setIsImporting] = useState(false);

  const parsedPreview = jsonText.trim() ? parseTemplateJson(jsonText).template : undefined;

  function handleFileUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;

    const reader = new FileReader();
    reader.onload = (event) => {
      const content = event.target?.result as string;
      if (content) {
        setJsonText(content);
        setError(null);
      }
    };
    reader.readAsText(file);
  }

  async function handleImport() {
    setError(null);
    if (!jsonText.trim()) {
      setError(t("Paste JSON or upload a file"));
      return;
    }

    const parsed = parseTemplateJson(jsonText);
    if (!parsed.template) {
      setError(parsed.error);
      return;
    }

    setIsImporting(true);
    try {
      const created = await api.workouts.templates.create(parsed.template);
      setIsOpen(false);
      setJsonText("");
      router.push(`/workouts/t/${created.templateId}`);
      router.refresh();
    } catch (e) {
      setError(apiErrorMessage(e, "workout.templateImportFailed"));
    } finally {
      setIsImporting(false);
    }
  }

  function handleClose() {
    setIsOpen(false);
    setJsonText("");
    setError(null);
  }

  return (
    <>
      <button
        type="button"
        onClick={() => setIsOpen(true)}
        className="max-sm:flex max-sm:size-11 size-12 inline-flex items-center justify-center rounded-full bg-white/[0.06] text-muted-foreground hover:text-foreground hover:bg-white/10 transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
        title={t("workout.Import Template")}
        aria-label={t("workout.Import Template")}
      >
        <Download className="size-5" />
      </button>

      {isOpen && (
        <ModalOverlay
          open
          onClose={handleClose}
          label={t("Import Workout Sjabloon")}
        >
          <div className="relative w-full max-w-lg bg-card rounded-2xl ring-1 ring-foreground/10 p-5 sm:p-6 overflow-hidden max-h-[90vh] flex flex-col">
            <button
              type="button"
              onClick={handleClose}
              className="absolute top-2 right-2 min-h-11 min-w-11 inline-flex items-center justify-center text-muted-foreground hover:text-foreground rounded-lg transition-colors cursor-pointer"
              aria-label={t("Sluiten")}
            >
              <X className="size-5" />
            </button>

            <div className="flex items-center gap-3 mb-4 pr-10">
              <div className="p-2.5 rounded-xl bg-brand/10 text-brand shrink-0">
                <Download className="size-6" />
              </div>
              <div>
                <h2 className="text-lg font-semibold text-foreground">
                  {t("Import Workout Sjabloon")}
                </h2>
                <p className="text-xs text-muted-foreground">
                  {t("Paste JSON or upload a file")}
                </p>
              </div>
            </div>

            <div className="flex-1 overflow-y-auto space-y-4 px-1.5 py-1 -mx-1.5">
              {error && (
                <div role="alert" className="flex items-start gap-2 p-3 text-xs rounded-xl bg-destructive/10 text-destructive ring-1 ring-destructive/20 m-0.5">
                  <AlertCircle className="size-4 shrink-0 mt-0.5" />
                  <span>{error}</span>
                </div>
              )}

              <div>
                <div className="flex items-center justify-between mb-1.5 px-0.5">
                  <label htmlFor="import-json" className="block text-xs font-medium text-muted-foreground">
                    {t("JSON data")}
                  </label>
                  <label className="min-h-11 text-xs text-brand hover:underline cursor-pointer flex items-center gap-1 font-medium has-[:focus-visible]:ring-3 has-[:focus-visible]:ring-ring/50 rounded-md px-1">
                    <Upload className="size-3" />
                    <span>{t("Select JSON file")}</span>
                    <input
                      type="file"
                      accept=".json,application/json"
                      onChange={handleFileUpload}
                      className="sr-only"
                    />
                  </label>
                </div>
                <div className="p-0.5">
                  <textarea
                    id="import-json"
                    rows={6}
                    value={jsonText}
                    onChange={(e) => {
                      setJsonText(e.target.value);
                      setError(null);
                    }}
                    placeholder={`{\n  "name": "Full Body A",\n  "exercises": [\n    {\n      "exerciseName": "Bench Press",\n      "sets": 3,\n      "reps": 10\n    }\n  ]\n}`}
                    className="w-full rounded-xl bg-foreground/5 border border-white/10 p-3 text-xs font-mono text-foreground placeholder:text-muted-foreground focus:outline-none focus:ring-2 focus:ring-brand"
                  />
                </div>
              </div>

              {parsedPreview && (
                <div className="rounded-xl bg-white/5 ring-1 ring-white/10 p-3.5 space-y-2 text-xs m-0.5">
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-brand text-sm flex items-center gap-1.5">
                      <CheckCircle2 className="size-4 text-brand" />
                      {parsedPreview.name}
                    </span>
                    <span className="text-muted-foreground font-medium">
                      {parsedPreview.exercises.length} {parsedPreview.exercises.length === 1 ? t("exercise") : t("exercises")}
                    </span>
                  </div>

                  {parsedPreview.description && (
                    <p className="text-muted-foreground text-xs line-clamp-2">
                      {parsedPreview.description}
                    </p>
                  )}

                  <div className="pt-2 border-t border-white/5 space-y-1 max-h-32 overflow-y-auto pr-1">
                    {parsedPreview.exercises.map((ex, idx) => (
                      <div key={idx} className="flex items-center justify-between text-zinc-300">
                        <span className="truncate font-medium">{ex.exerciseName}</span>
                        <span className="text-muted-foreground text-[11px] shrink-0 ml-2">
                          {ex.sets}x {ex.reps || !ex.duration ? `${ex.reps} ${t("reps")}` : formatClock(ex.duration)} {ex.weight ? `• ${formatNumberNl(ex.weight)} kg` : ""}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>

            <div className="flex items-center justify-end gap-2 pt-3 mt-1 shrink-0">
              <Button
                type="button"
                variant="outline"
                onClick={handleClose}
                disabled={isImporting}
                className="min-h-11"
              >
                {t("Cancel")}
              </Button>
              <Button
                type="button"
                onClick={handleImport}
                disabled={isImporting || !jsonText.trim()}
                className="min-h-11 bg-brand text-zinc-900 hover:bg-brand-hover font-medium"
              >
                {isImporting ? t("Importing...") : t("Import")}
              </Button>
            </div>
          </div>
        </ModalOverlay>
      )}
    </>
  );
}
