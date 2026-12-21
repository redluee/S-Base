import type { NotesImportResult } from "@backend/types/notes-import";
import { t } from "@/lib/lang";
import { mappingTarget, reasonText, reportCounts, sourceLabel } from "./report";

function SourceList({ title, ids }: { title: string; ids: string[] }) {
  if (ids.length === 0) return null;
  return (
    <section>
      <h3 className="text-sm font-medium">{title}</h3>
      <ul className="mt-1 space-y-1 text-sm">
        {ids.map((id) => (
          <li key={id} className="break-all">
            {sourceLabel(id)}
          </li>
        ))}
      </ul>
    </section>
  );
}

export function ReportView({ report }: { report: NotesImportResult }) {
  return (
    <div className="mt-4 space-y-4 rounded-2xl bg-muted p-4" aria-live="polite">
      <p className="text-sm text-muted-foreground">
        {report.dryRun ? t("notes.import.dryRunReport") : t("notes.import.confirmed")} ·{" "}
        {t("notes.import.created", { n: String(report.created) })} ·{" "}
        {t("notes.import.updated", { n: String(report.updated) })} ·{" "}
        {t("notes.import.changedByUserCount", { n: String(report.changedByUser.length) })}
      </p>
      <SourceList title={t("notes.import.changedByUser")} ids={report.changedByUser} />
      <SourceList title={t("notes.import.removedByUser")} ids={report.removedByUser} />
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
      <SourceList title={t("notes.import.unreferencedFiles")} ids={report.unreferencedFiles} />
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
