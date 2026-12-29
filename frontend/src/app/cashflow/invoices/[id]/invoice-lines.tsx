import type { CashflowInvoiceFull } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../../cashflow-format";
import { RowGroup } from "../../list-row";
import { ROW_TONE } from "../../styles";
import { lineText } from "./invoice-view";

/** What was charged. The total is at the top of the page. */
export function InvoiceLines({ invoice }: { invoice: CashflowInvoiceFull }) {
  if (invoice.lines.length === 0) return null;
  return (
    <RowGroup label={t("Factuurregels")}>
      {invoice.lines.map((line) => {
        const { title, meta, isMissing } = lineText(line, invoice.dateCreated);
        return (
          <li key={line.id} className={cn("flex min-h-16 items-center gap-x-4 gap-y-1 px-4 py-3 max-[19rem]:flex-wrap", ROW_TONE)}>
            {/* These do not open, so a long description is shown in full. */}
            <span className="flex min-w-0 flex-1 flex-col gap-0.5 max-[19rem]:basis-full">
              <span className={cn("text-fin-body font-semibold wrap-anywhere", isMissing ? "text-fin-danger" : "text-fin-fg")}>{title}</span>
              {meta && <span className="text-fin-meta font-medium text-fin-muted">{meta}</span>}
            </span>
            <span className="fin-num shrink-0 text-base whitespace-nowrap text-fin-fg">{formatEuro(line.totalCost)}</span>
          </li>
        );
      })}
    </RowGroup>
  );
}
