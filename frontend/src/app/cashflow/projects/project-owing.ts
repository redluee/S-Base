import type { CashflowProject } from "@/lib/api";
import { t } from "@/lib/lang";
import { owedBy } from "../clients/client-summary";
import type { Tone } from "../list-row";

/** What still has to come in for a project, for its row in the list: what is late, else what is open, else nothing. */
export function projectOwing(
  project: Pick<CashflowProject, "totalOpen" | "totalOverdue">,
): { value?: string; note?: string; noteTone?: Tone } {
  const { late, open } = owedBy(project);
  if (late) return { value: late, note: t("Te laat"), noteTone: "danger" };
  return open ? { value: open, note: t("Openstaand") } : {};
}
