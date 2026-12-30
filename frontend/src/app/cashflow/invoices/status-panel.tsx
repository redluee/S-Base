import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { AnimatedEuro } from "../animated-euro";
import { type Look, SOLID, STATUS_LOOKS } from "../hues";
import { StatLabel, StatPanel } from "../stat-panel";
import { FOCUS, PRESS } from "../styles";
import { invoiceTotal, matchesStatus } from "./invoice-utils";

const PARTS: { status: string; label: string; look: Look }[] = [
  { status: "open", label: "Openstaand", look: STATUS_LOOKS.sent },
  { status: "overdue", label: "Te laat", look: STATUS_LOOKS.overdue },
  { status: "draft", label: "cashflow.drafts", look: STATUS_LOOKS.draft },
  { status: "paid", label: "Betaald", look: STATUS_LOOKS.paid },
];

/**
 * How many invoices there are of each status and what they add up to. A press shows only those, a second press all of
 * them again. "Openstaand" has what is late in it too, because that also still has to come in.
 */
export function StatusPanel({ invoices, chosen, onChoose }: {
  /** What the other filters leave over, whatever its status. */
  invoices: CashflowInvoiceSummary[];
  chosen: string;
  onChoose: (status: string) => void;
}) {
  return (
    <div role="group" aria-label={t("Status")}>
      <StatPanel band="invoices" className="lg:grid-cols-4">
        {PARTS.map(({ status, label, look }) => {
          const own = invoices.filter((invoice) => matchesStatus(invoice.status, status));
          const active = chosen === status;
          // Nothing late is good news: no red for it.
          const shown = status === "overdue" && own.length === 0 ? { ...look, hue: "grey" as const } : look;
          return (
            <button
              key={status}
              type="button"
              aria-pressed={active}
              onClick={() => onChoose(active ? "" : status)}
              className={cn(
                "@container relative flex min-w-0 cursor-pointer flex-col gap-1.5 rounded-fin-tile px-2.5 pt-2 pb-3 text-left max-[22.4rem]:px-1.5 hover:bg-fin-fg/6 sm:px-3",
                active && "bg-fin-fg/8",
                PRESS,
                FOCUS,
              )}
            >
              <span className="flex items-center justify-between gap-2">
                <StatLabel look={shown}>{t(label)}</StatLabel>
                <span className="text-sm font-semibold text-fin-fg tabular-nums">{own.length}</span>
              </span>
              <span className={cn("fin-num cf-fit wrap-anywhere", own.length === 0 ? "text-fin-subtle" : "text-fin-strong")}>
                <AnimatedEuro amount={invoiceTotal(own)} />
              </span>
              <span
                aria-hidden="true"
                className={cn(
                  "absolute inset-x-3 bottom-1 h-0.75 origin-left rounded-full transition-[scale] duration-560 ease-fin-out",
                  SOLID[shown.hue],
                  active ? "scale-x-100" : "scale-x-0",
                )}
              />
            </button>
          );
        })}
      </StatPanel>
    </div>
  );
}
