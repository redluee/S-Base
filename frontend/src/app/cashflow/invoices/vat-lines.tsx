import type { VatGroup } from "@backend/shared/cashflow";
import { t } from "@/lib/lang";
import { formatEuro } from "../cashflow-format";
import { vatName } from "./invoice-utils";

/** How the total came about: what it is without btw, and the btw per rate. Nothing when none is charged. */
export function VatLines({ groups, net }: { groups: VatGroup[]; net: number }) {
  if (groups.length === 0) return null;
  const rows = [
    { label: t("cashflow.withoutVatTotal"), amount: net },
    // Over which part only needs saying when it is not all of it.
    ...groups.map((group) => ({
      label: group.net === net ? vatName(group.rate) : t("cashflow.vatOver", { vat: vatName(group.rate), amount: formatEuro(group.net) }),
      amount: group.vat,
    })),
  ];
  return (
    <dl className="flex flex-col gap-1 px-4 text-sm font-medium text-fin-muted">
      {rows.map(({ label, amount }) => (
        <div key={label} className="flex flex-wrap justify-between gap-x-4">
          <dt>{label}</dt>
          <dd className="ml-auto text-fin-fg tabular-nums">{formatEuro(amount)}</dd>
        </div>
      ))}
    </dl>
  );
}
