"use client";

import { useState } from "react";
import { Check, RotateCcw } from "lucide-react";
import { wishPrice } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { Chip } from "@/components/motion/chip";
import { useLists } from "../lists-context";
import type { CardExtraProps } from "../shared/card-spec";
import { pillButton } from "../shared/list-theme";
import { formatRange } from "../shared/price";
import { PriceInput } from "./price-input";
import { chosenOption } from "./wishlist-options";
import { resolvePrice } from "./wishlist-price";

export function WishCardHead({ item, list }: CardExtraProps) {
  const { index, actions } = useLists();
  const groups = index.groupsOf(list.id);
  const [bad, setBad] = useState<"min" | "max" | null>(null);
  const done = item.status === "done";
  const chosen = chosenOption(item.options);
  const followed = chosen?.priceCents != null ? wishPrice(item) : null;

  const save = (min: string, max: string) => {
    const result = resolvePrice(min, max);
    setBad(result.ok ? null : result.field);
    if (!result.ok) return;
    if (result.priceCents !== item.priceCents || result.priceMaxCents !== item.priceMaxCents) {
      actions.patch("items", item.id, { priceCents: result.priceCents, priceMaxCents: result.priceMaxCents });
    }
  };

  return (
    <div className="space-y-4">
      {groups.length > 0 && (
        <div role="group" aria-label={t("lists.wishlist.person")} className="flex flex-wrap items-center gap-2">
          <span className="mr-1 text-xs text-muted-foreground">{t("lists.wishlist.person")}</span>
          <Chip active={item.groupId === null} onClick={() => actions.patch("items", item.id, { groupId: null })}>
            {t("lists.wishlist.nobody")}
          </Chip>
          {groups.map((group) => (
            <Chip key={group.id} active={item.groupId === group.id} onClick={() => actions.patch("items", item.id, { groupId: group.id })}>
              {group.name}
            </Chip>
          ))}
        </div>
      )}
      <div className="flex items-start gap-3">
        <PriceInput
          value={item.priceCents}
          label={t("lists.wishlist.price")}
          invalid={bad === "min"}
          onCommit={(text) => save(text, priceText(item.priceMaxCents))}
          className="flex-1"
        />
        <PriceInput
          value={item.priceMaxCents}
          label={t("lists.wishlist.priceMax")}
          invalid={bad === "max"}
          onCommit={(text) => save(priceText(item.priceCents), text)}
          className="flex-1"
        />
      </div>
      {bad && (
        <p role="alert" className="-mt-2 px-1 text-xs text-destructive">
          {t("lists.invalidPrice")}
        </p>
      )}
      {followed && (
        <p className="-mt-2 px-1 text-xs text-muted-foreground">
          {t("lists.wishlist.followsChoice", { price: formatRange(followed) })}
        </p>
      )}
      <button type="button" className={pillButton} onClick={() => (done ? actions.reopen(item.id) : actions.complete(item.id))}>
        {done ? <RotateCcw className="size-4" aria-hidden="true" /> : <Check className="size-4" aria-hidden="true" />}
        {t(done ? "lists.wishlist.reopen" : "lists.wishlist.markDone")}
      </button>
    </div>
  );
}

function priceText(cents: number | null): string {
  return cents === null ? "" : String(cents / 100);
}
