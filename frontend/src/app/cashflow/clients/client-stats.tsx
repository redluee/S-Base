import { sumAmounts } from "@backend/shared/cashflow";
import { Hourglass, ReceiptText, Timer, TrendingUp } from "lucide-react";
import type { CashflowClient } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount, formatEuro } from "../cashflow-format";
import { Stat } from "../stat-panel";
import { CARD, SECTION_TITLE } from "../styles";

const YEARS_SHOWN = 5;
/** The same marks as in the chart of the overview. */
const PARTS = [
  { key: "paid", label: "Omzet", mark: "bg-fin-income-deep" },
  { key: "open", label: "Openstaand", mark: "bg-fin-acct-yellow" },
  { key: "planned", label: "cashflow.planned", mark: "border-2 border-dashed border-fin-acct-cyan bg-fin-acct-cyan/12" },
] as const;

/** What a client brought in per year, with what is still open or planned behind it. */
function PerYear({ years }: { years: CashflowClient["stats"]["years"] }) {
  const shown = years.toReversed().slice(0, YEARS_SHOWN);
  const totalOf = (entry: (typeof years)[number]) => sumAmounts(PARTS.map(({ key }) => Math.max(entry[key], 0)));
  const highest = Math.max(...shown.map(totalOf), 1);
  const used = PARTS.filter(({ key }) => shown.some((entry) => entry[key] > 0));
  return (
    <section aria-label={t("cashflow.perYear")} className="flex flex-col gap-3 px-2.5 pt-3 pb-2.5 sm:px-3">
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
        <h3 className={SECTION_TITLE}>{t("cashflow.perYear")}</h3>
        <ul className="flex flex-wrap gap-x-3 text-xs font-medium text-fin-muted">
          {used.map(({ key, label, mark }) => (
            <li key={key} className="flex items-center gap-1.5">
              <span aria-hidden="true" className={cn("size-2.5 rounded-[3px]", mark, key === "planned" && "border")} />
              {t(label)}
            </li>
          ))}
        </ul>
      </div>
      <ul className="flex flex-col gap-2.5">
        {shown.map((entry) => (
          <li key={entry.year} className="grid grid-cols-[2.5rem_1fr_auto] items-center gap-3 text-sm">
            <span className="font-medium text-fin-subtle tabular-nums">{entry.year}</span>
            <span aria-hidden="true" className="flex h-4 origin-left animate-cf-widen gap-0.5">
              {PARTS.filter(({ key }) => entry[key] > 0).map(({ key, mark }) => (
                <span key={key} style={{ width: `${(entry[key] / highest) * 100}%` }} className={cn("min-w-1 last:rounded-r-md first:rounded-l-sm", mark)} />
              ))}
            </span>
            <span className="fin-num text-right text-fin-fg">
              {formatEuro(totalOf(entry))}
              <span className="sr-only">{PARTS.filter(({ key }) => entry[key] > 0).map(({ key, label }) => `, ${t(label)} ${formatEuro(entry[key])}`)}</span>
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** The figures of one client: what came in, what still has to, what an invoice usually is and how fast it is paid, in one card. */
export function ClientStats({ client, share }: {
  client: CashflowClient;
  /** Of all income, in whole percents. */
  share: number | null;
}) {
  const { stats, totalOpen } = client;
  if (stats.years.length === 0) return null;
  return (
    <div className={cn(CARD, "@container flex flex-col p-2 in-[[role=dialog]]:bg-fin-inset")}>
      <div className="grid grid-cols-2 gap-1 max-[19rem]:grid-cols-1 @lg:grid-cols-4">
        <Stat
          look={{ icon: TrendingUp, hue: "green" }}
          label={t("Omzet")}
          amount={stats.income}
          note={share === null ? undefined : t("cashflow.shareOfIncome", { share: String(share) })}
        />
        <Stat
          look={{ icon: Hourglass, hue: "yellow" }}
          label={t("Openstaand")}
          amount={totalOpen}
          note={formatCount("cashflow.invoiceCount", stats.chargedCount - stats.paidCount)}
        />
        {stats.averageInvoice !== null && (
          <Stat look={{ icon: ReceiptText, hue: "violet" }} label={t("cashflow.averageInvoice")} amount={stats.averageInvoice} note={t("cashflow.withoutVatShort")} />
        )}
        {stats.daysToPay !== null && (
          <Stat look={{ icon: Timer, hue: "cyan" }} label={t("cashflow.paysAfter")} value={formatCount("cashflow.dayCount", stats.daysToPay)} note={t("cashflow.onAverage")} />
        )}
      </div>
      <PerYear years={stats.years} />
    </div>
  );
}
