import type { NotesImportReport } from "@backend/types/notes";
import { t } from "@/lib/lang";
import { mappingTarget, reasonText, reportCounts } from "./report";

export function ReportView({ report }: { report: NotesImportReport }) {
  return (
    <div className="mt-4 space-y-4 rounded-2xl bg-muted p-4" aria-live="polite">
      <p className="text-sm text-muted-foreground">
        {report.dryRun ? t("notes.import.dryRunReport") : t("notes.import.confirmed")} ·{" "}
        {t("notes.import.created", { n: String(report.created) })} ·{" "}
        {t("notes.import.updated", { n: String(report.updated) })}
      </p>
      <section>
        <h3 className="text-sm font-medium">{t("notes.import.counts")}</h3>
        <ul className="mt-1 grid grid-cols-2 gap-x-6 text-sm sm:grid-cols-3">
          {reportCounts(report).map(([label, n]) => (
            <li key={label} className="flex justify-between">
              <span>{label}</span>
              <span className="tabular-nums">{n}</span>
            </li>
          ))}
        </ul>
      </section>
      {report.mappings.length > 0 && (
        <section>
          <h3 className="text-sm font-medium">{t("notes.import.mappings")}</h3>
          <ul className="mt-1 space-y-1 text-sm">
            {report.mappings.map((m) => (
              <li key={m.sourceId}>
                {m.sourceLabel} → {mappingTarget(m.targetLabel)}
              </li>
            ))}
          </ul>
        </section>
      )}
      <section>
        <h3 className="text-sm font-medium">{t("notes.import.unfit")}</h3>
        {report.unfit.length === 0 ? (
          <p className="mt-1 text-sm text-muted-foreground">{t("notes.import.unfitNone")}</p>
        ) : (
          <ul className="mt-1 space-y-1 text-sm">
            {report.unfit.map((u) => (
              <li key={u.sourceId}>
                {u.sourceId.replace(/^obsidian:note:/, "")}: {reasonText(u.reason)}
              </li>
            ))}
          </ul>
        )}
      </section>
      {report.warnings.length > 0 && (
        <section>
          <h3 className="text-sm font-medium">{t("notes.import.warnings")}</h3>
          <ul className="mt-1 space-y-1 text-sm">
            {report.warnings.map((w) => (
              <li key={w}>{reasonText(w)}</li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
