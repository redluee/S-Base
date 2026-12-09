"use client";

import { useRef, useState } from "react";
import type { FinanceData, FinanceImportOrder, FinanceImportPreview, FinanceImportResult } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { parseMoney } from "./lib/finance";
import { formatCount } from "./lib/finance-format";
import {
  createRequestGate,
  detectImportFormat,
  initialImportChoices,
  readImportFile,
  reviewImport,
  type ImportChoice,
} from "./lib/finance-import";
import { ImportPreview } from "./import-preview";
import { ImportDone, ImportIdle, ImportOrderSelect, ImportProgress } from "./import-stages";
import { Action, errorText, panel } from "./ui";

type Stage = "idle" | "checking" | "error" | "preview" | "importing" | "done";

/**
 * Import card: idle (file picker) → checking → preview (mapping, anchors, day selection) → importing → done,
 * with an error state that keeps the file so a different CSV order can be tried.
 * Only the latest file read / preview request may apply its result (picking another file or cancelling drops older ones).
 */
export function ImportCard({
  data,
  refresh,
  toast,
}: {
  data: FinanceData;
  /** Reloads everything the import touches (data, report, subscriptions, transactions). */
  refresh: () => Promise<void>;
  toast: (message: string) => void;
}) {
  const [stage, setStage] = useState<Stage>("idle");
  const [fileName, setFileName] = useState("");
  const [content, setContent] = useState("");
  const [order, setOrder] = useState<FinanceImportOrder>("descending");
  const [preview, setPreview] = useState<FinanceImportPreview | null>(null);
  const [anchors, setAnchors] = useState<Record<string, string>>({});
  const [confirmedAnchors, setConfirmedAnchors] = useState<Record<string, number>>({});
  const [choices, setChoices] = useState<Record<string, ImportChoice>>({});
  const [error, setError] = useState("");
  const [result, setResult] = useState<{ count: number; name: string; imported: FinanceImportResult } | null>(null);
  const [gate] = useState(createRequestGate);
  const fileInput = useRef<HTMLInputElement>(null);
  const busy = stage === "checking" || stage === "importing";

  function reset() {
    gate.cancel();
    setStage("idle");
    setFileName("");
    setContent("");
    setOrder("descending");
    setPreview(null);
    setAnchors({});
    setConfirmedAnchors({});
    setChoices({});
    setError("");
    setResult(null);
    if (fileInput.current) fileInput.current.value = "";
  }

  async function analyze(
    text: string,
    nextOrder: FinanceImportOrder,
    rawAnchors: Record<string, string>,
    keepPreview = false,
  ) {
    const token = gate.next();
    setStage("checking");
    setError("");
    try {
      const entered = Object.fromEntries(
        Object.entries(rawAnchors)
          .filter(([, value]) => value.trim())
          .map(([key, value]) => [key, parseMoney(value)]),
      );
      const analyzed = await financeApi.previewImport(text, nextOrder, entered);
      if (!gate.current(token)) return;
      setConfirmedAnchors(entered);
      setChoices(initialImportChoices(analyzed.sources, data, (source) => t("finance.import.defaultName", { suffix: source.label })));
      setPreview(analyzed);
      setStage("preview");
    } catch (failure) {
      if (!gate.current(token)) return;
      setError(errorText(failure));
      if (keepPreview && preview) setStage("preview");
      else {
        setPreview(null);
        setStage("error");
      }
    }
  }

  async function choose(file: File | undefined) {
    if (!file) return;
    reset();
    const token = gate.next();
    setFileName(file.name);
    setStage("checking");
    try {
      const text = await readImportFile(file);
      if (!gate.current(token)) return;
      setContent(text);
      await analyze(text, "descending", {});
    } catch (failure) {
      if (!gate.current(token)) return;
      setError(errorText(failure));
      setStage("error");
    }
  }

  const review = preview ? reviewImport(preview.sources, choices, data) : null;

  async function save() {
    if (!review) return;
    setStage("importing");
    setError("");
    try {
      const imported = await financeApi.importBalances(content, order, review.selections, confirmedAnchors);
      setResult({ count: review.selectedCount, name: fileName, imported });
      setPreview(null);
      setContent("");
      setChoices({});
      setAnchors({});
      setConfirmedAnchors({});
      setStage("done");
      toast(t("finance.import.card.toast", { count: formatCount(review.selectedCount) }));
      await refresh().catch(() => {});
    } catch (failure) {
      setError(errorText(failure));
      setStage("preview");
    }
  }

  const csv = content !== "" && detectImportFormat(content) === "ing-csv";
  const orderSelect = csv && (
    <ImportOrderSelect
      order={order}
      disabled={busy}
      onChange={(next) => {
        setOrder(next);
        void analyze(content, next, anchors);
      }}
    />
  );

  return (
    <section aria-labelledby="fin-import-title" className={`${panel} flex flex-col gap-4`}>
      <div className="flex flex-col gap-1">
        <h3 id="fin-import-title" className="text-[17px] font-semibold text-fin-fg">
          {t("finance.import.card.title")}
        </h3>
        <p className="text-sm leading-[1.45] text-fin-muted">{t("finance.import.card.help")}</p>
      </div>

      {stage === "idle" && <ImportIdle inputRef={fileInput} onFile={(file) => void choose(file)} />}

      {(stage === "checking" || stage === "importing") && (
        <ImportProgress
          key={stage}
          label={t(stage === "checking" ? "finance.import.card.checking" : "finance.import.card.importing", { name: fileName })}
          slow={stage === "importing"}
        />
      )}

      {stage === "error" && (
        <div className="flex flex-col gap-3">
          <p role="alert" className="text-sm text-fin-danger">
            {error}
          </p>
          {orderSelect}
          <Action size="sm" variant="secondary" className="self-start" onClick={reset}>
            {t("finance.import.card.another")}
          </Action>
        </div>
      )}

      {stage === "preview" && preview && review && (
        <ImportPreview
          fileName={fileName}
          preview={preview}
          review={review}
          data={data}
          choices={choices}
          anchors={anchors}
          orderSelect={orderSelect}
          busy={busy}
          error={error}
          onChoice={(sourceKey, choice) => setChoices({ ...choices, [sourceKey]: choice })}
          onAnchor={(sourceKey, value) => setAnchors({ ...anchors, [sourceKey]: value })}
          onRecheck={() => void analyze(content, order, anchors, true)}
          onCancel={reset}
          onSave={() => void save()}
        />
      )}

      {stage === "done" && result && (
        <ImportDone count={result.count} name={result.name} imported={result.imported} onAnother={reset} />
      )}
    </section>
  );
}
