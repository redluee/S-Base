import type { InvoiceStatus } from "@backend/shared/cashflow";
import { Check, CircleAlert, Clock, FilePen } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

/** Only what needs attention gets a colour; the icon and the word say the same without it. */
const STATUSES = {
  draft: { icon: FilePen, label: "Concept", tone: "text-muted-foreground" },
  sent: { icon: Clock, label: "Openstaand", tone: "text-amber-300" },
  overdue: { icon: CircleAlert, label: "Te laat", tone: "text-destructive" },
  paid: { icon: Check, label: "Betaald", tone: "text-muted-foreground" },
} satisfies Record<InvoiceStatus, unknown>;

export function InvoiceStatusLabel({ status, className }: { status: InvoiceStatus; className?: string }) {
  const { icon: Icon, label, tone } = STATUSES[status];
  return (
    <span className={cn("inline-flex items-center gap-1.5 font-medium whitespace-nowrap", tone, className)}>
      <Icon className="size-4 shrink-0" aria-hidden="true" />
      {t(label)}
    </span>
  );
}
