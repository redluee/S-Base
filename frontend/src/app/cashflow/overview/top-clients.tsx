import { sumAmounts } from "@backend/shared/cashflow";
import { ChevronRight, Users } from "lucide-react";
import Link from "next/link";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro } from "../cashflow-format";
import { broughtIn } from "../clients/client-figures";
import { ClientAvatar, RowIcon } from "../icon-tile";
import { rowDelay } from "../list-row";
import { CARD, FOCUS, INSET_FOCUS, ONE_LINE, SECTION_TITLE, TEXT_BUTTON } from "../styles";

const SHOWN = 4;

/** Who brought in the most in the chosen year, with their part of all of it. A year to come has what is planned instead. */
export function TopClients({ clients, year }: { clients: CashflowClient[]; year: number }) {
  const { isPlanned, amounts } = broughtIn(clients, year);
  if (amounts.length === 0) return null;
  const all = sumAmounts(amounts.map(({ amount }) => amount));
  return (
    <section aria-labelledby="top-clients" className={cn(CARD, "flex flex-col gap-2 p-4 sm:p-5")}>
      <div className="flex items-center gap-2.5">
        <RowIcon icon={Users} hue="pink" />
        <h2 id="top-clients" className={cn(SECTION_TITLE, "min-w-0 flex-1")}>
          {t(isPlanned ? "cashflow.plannedPerClient" : "cashflow.topClients")}
        </h2>
        <Link href="/cashflow/clients" className={cn(TEXT_BUTTON, "-my-2 -mr-3", FOCUS)}>
          {t("cashflow.allClients")}
          <ChevronRight className="size-4" aria-hidden="true" />
        </Link>
      </div>
      <ul className="-mx-2 flex flex-col">
        {amounts.slice(0, SHOWN).map(({ client, amount }, index) => {
          const share = Math.round((amount / all) * 100);
          return (
            <li key={client.id} className="animate-cf-row" style={rowDelay(index)}>
              <Link
                href={`/cashflow/clients?client=${client.id}`}
                className={cn("flex min-h-14 items-center gap-3 rounded-fin-field px-2 py-2 transition-colors hover:bg-fin-raised", INSET_FOCUS)}
              >
                <ClientAvatar id={client.id} name={client.name} />
                <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                  <span className="flex items-baseline justify-between gap-3">
                    <span className={cn(ONE_LINE, "min-w-0 text-sm font-semibold text-fin-fg")}>{client.name}</span>
                    <span className="fin-num shrink-0 text-sm text-fin-fg">{formatEuro(amount)}</span>
                  </span>
                  <span className="flex items-center gap-2">
                    {/* In the colour the chart has for it. */}
                    <span aria-hidden="true" className="h-1.5 flex-1 overflow-hidden rounded-full bg-fin-raised">
                      <span style={{ width: `${share}%` }} className={cn("block h-full origin-left animate-cf-widen rounded-full", isPlanned ? "bg-fin-acct-cyan" : "bg-fin-income-deep")} />
                    </span>
                    <span className="w-9 text-right text-xs font-medium text-fin-muted tabular-nums">{share}%</span>
                  </span>
                </span>
              </Link>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
