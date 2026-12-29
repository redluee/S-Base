import type { InvoiceStatus } from "@backend/shared/cashflow";
import { cn } from "@/lib/utils";
import { statusWord } from "./invoice-utils";

/** Only what needs attention gets a colour. */
export function InvoiceStatusLabel({ status, className }: { status: InvoiceStatus; className?: string }) {
  return (
    <span className={cn("font-medium whitespace-nowrap", status === "overdue" ? "text-fin-danger" : "text-fin-muted", className)}>
      {statusWord(status)}
    </span>
  );
}
