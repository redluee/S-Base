import type { NotesImportReport } from "@backend/types/notes";
import { t } from "@/lib/lang";

export function reasonText(raw: string): string {
  const [key = "", a = "", b = ""] = raw.split(":");
  const arg = key === "notes.import.attachmentKind" ? t(`notes.import.kind.${a}`) : a;
  return t(key, { a: arg, b });
}

export function mappingTarget(label: string): string {
  const [target = "", context = ""] = label.split(":");
  if (!context) return label;
  return `${t(target === "project" ? "notes.import.targetProject" : "notes.import.targetContext")}, ${t(`notes.context.${context}`)}`;
}

export function reportCounts(report: NotesImportReport): [string, number][] {
  return Object.entries(report.counts).map(([type, n]) => [t(`notes.type.${type}`), n ?? 0]);
}
