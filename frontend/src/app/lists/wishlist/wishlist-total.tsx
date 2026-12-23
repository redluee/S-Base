"use client";

import type { WishTotal } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { RollingDigits } from "@/components/motion/rolling-digits";
import { formatRange } from "../shared/price";
import { euroDigits, toEuros } from "./wishlist-state";

function Amount({ euros }: { euros: number }) {
  return (
    <span aria-hidden="true" className="inline-flex items-baseline">
      <span className="mr-1 text-xl text-muted-foreground">€</span>
      {euroDigits(euros).map(({ key, digit, separator }) => (
        <span key={key} className="inline-flex">
          {separator && <span className="px-px text-muted-foreground">.</span>}
          <RollingDigits value={digit} />
        </span>
      ))}
    </span>
  );
}

export function WishlistTotal({ total, count }: { total: WishTotal; count: number }) {
  const min = toEuros(total.min);
  const max = toEuros(total.max);
  const ranged = max > min;
  const spoken = formatRange({ min: total.min, max: total.max });
  const parts = [t("lists.wishlist.open", { count: String(count) })];
  if (total.unpriced > 0) parts.push(t("lists.wishlist.unpriced", { count: String(total.unpriced) }));
  return (
    <section aria-label={t("lists.wishlist.total")} className="mt-4 px-1">
      <p className="text-xs text-muted-foreground">{t("lists.wishlist.total")}</p>
      <p className="mt-0.5 flex flex-wrap items-baseline gap-x-2 text-3xl leading-tight font-semibold text-foreground tabular-nums">
        <span className="sr-only" aria-live="polite">
          {spoken}
        </span>
        <Amount euros={min} />
        {ranged && (
          <>
            <span aria-hidden="true" className="text-xl text-muted-foreground">
              –
            </span>
            <Amount euros={max} />
          </>
        )}
      </p>
      <p className="mt-1 text-sm text-muted-foreground">{parts.join(" · ")}</p>
    </section>
  );
}
