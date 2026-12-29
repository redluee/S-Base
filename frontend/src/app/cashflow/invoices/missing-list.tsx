import { TriangleAlert } from "lucide-react";
import { t } from "@/lib/lang";

/** What is still missing on an invoice before it can go to a client. */
export function MissingList({ warnings }: { warnings: string[] }) {
  if (warnings.length === 0) return null;
  return (
    <div className="rounded-lg bg-amber-400/10 px-3 py-2.5 text-sm text-amber-200 ring-1 ring-amber-400/25">
      <p className="flex items-center gap-2 font-medium">
        <TriangleAlert className="size-4 shrink-0" aria-hidden="true" />
        {t("cashflow.missingTitle")}
      </p>
      <ul className="mt-1 list-disc space-y-0.5 pl-6">
        {warnings.map((warning) => (
          <li key={warning}>{warning}</li>
        ))}
      </ul>
    </div>
  );
}
