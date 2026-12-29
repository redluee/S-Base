import { sumAmounts } from "@backend/shared/cashflow";
import type { CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatCount, formatEuro } from "../cashflow-format";
import { STATUS_LOOKS } from "../hues";
import { RowIcon } from "../icon-tile";
import { InvoiceRow } from "../invoices/invoice-rows";
import { LinkRow, RowGroup } from "../list-row";
import { GROUP, SECTION_TITLE } from "../styles";
import { plannedIn, receivables } from "./receivables";

const SHOWN = 3;
const PLANNED_SHOWN = 8;

/** The drafts of a year to come, in the order in which they go out. */
export function PlannedInvoices({ invoices, year }: { invoices: CashflowInvoiceSummary[]; year: number }) {
  const planned = plannedIn(invoices, year);
  if (planned.length === 0) return null;
  return (
    <RowGroup label={t("cashflow.plannedIn", { year: String(year) })}>
      {planned.slice(0, PLANNED_SHOWN).map((invoice, index) => (
        <InvoiceRow key={invoice.id} invoice={invoice} index={index} />
      ))}
      {planned.length > PLANNED_SHOWN && (
        <LinkRow href={`/cashflow/invoices?status=draft&year=${year}`} label={t("cashflow.showAllPlanned")} detail={String(planned.length)} />
      )}
    </RowGroup>
  );
}

/** What still has to be paid, the longest overdue first, and what still has to be sent. */
export function ToReceive({ invoices, hidesDrafts = false }: { invoices: CashflowInvoiceSummary[]; hidesDrafts?: boolean }) {
  const { open, drafts, nothingSent } = receivables(invoices);
  const nothingOpen = invoices.length === 0 ? "cashflow.noInvoicesYet" : nothingSent ? "cashflow.nothingSent" : "cashflow.allPaid";
  return (
    <section aria-labelledby="to-receive" className="flex flex-col gap-2">
      <div className="flex items-baseline justify-between gap-3 px-1">
        <h2 id="to-receive" className={SECTION_TITLE}>
          {t("cashflow.toReceive")}
        </h2>
        {open.length > 0 && <p className="text-fin-meta font-medium text-fin-muted tabular-nums">{formatEuro(sumAmounts(open.map((invoice) => invoice.total)))}</p>}
      </div>
      <ul aria-label={t("cashflow.toReceive")} className={GROUP}>
        {open.length === 0 && (
          <li className="flex min-h-16 items-center gap-3 bg-fin-surface px-4 py-3 text-fin-body font-medium text-fin-subtle">
            <RowIcon {...STATUS_LOOKS[nothingSent ? "draft" : "paid"]} />
            {t(nothingOpen)}
          </li>
        )}
        {open.slice(0, SHOWN).map((invoice, index) => (
          <InvoiceRow key={invoice.id} invoice={invoice} rowDate="due" index={index} />
        ))}
        {open.length > SHOWN && <LinkRow href="/cashflow/invoices?status=open" label={t("cashflow.showAllOpen")} detail={String(open.length)} />}
        {drafts > 0 && !hidesDrafts && (
          <LinkRow
            href="/cashflow/invoices?status=draft"
            icon={<RowIcon {...STATUS_LOOKS.draft} />}
            label={formatCount("cashflow.draftCount", drafts)}
            detail={nothingSent ? undefined : t("cashflow.notSentYet")}
          />
        )}
      </ul>
    </section>
  );
}
