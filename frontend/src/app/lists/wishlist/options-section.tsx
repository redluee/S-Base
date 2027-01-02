"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import type { CardExtraProps } from "../shared/card-spec";
import { parseWishInput } from "../shared/parsers";
import { OptionCard } from "./option-card";
import { orderOptions } from "./wishlist-options";
import { useOptionFlip } from "./use-option-flip";

function AddOption({ itemId }: { itemId: string }) {
  const { actions } = useLists();
  const [text, setText] = useState("");

  const submit = () => {
    const input = parseWishInput(text);
    if (!input.title) return;
    const created = actions.createOption(itemId, { title: input.title, url: input.url, priceCents: input.priceCents });
    if (input.url && (created.title === input.url || input.priceCents === null)) void actions.preview(created.id, true);
    setText("");
  };

  return (
    <li className="flex w-[252px] shrink-0 snap-start flex-col justify-center gap-2 rounded-xl p-3 ring-1 ring-dashed ring-foreground/15">
      <input
        type="text"
        value={text}
        aria-label={t("lists.wishlist.optionAdd")}
        placeholder={t("lists.wishlist.optionPlaceholder")}
        autoComplete="off"
        onChange={(e) => setText(e.target.value)}
        onKeyDown={(e) => {
          if (e.key !== "Enter") return;
          e.preventDefault();
          submit();
        }}
        className="min-h-11 rounded-lg bg-foreground/[0.06] px-3 text-sm text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
      />
      <button
        type="button"
        disabled={!text.trim()}
        onClick={submit}
        className="flex min-h-11 items-center justify-center gap-1.5 rounded-lg bg-foreground/[0.06] text-[13px] font-medium text-foreground transition-[background-color,scale] hover:bg-foreground/10 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-40"
      >
        <Plus className="size-4" aria-hidden="true" />
        {t("lists.wishlist.optionAdd")}
      </button>
    </li>
  );
}

export function OptionsSection({ item, color }: CardExtraProps) {
  const { index } = useLists();
  const options = orderOptions(index.optionsOf(item.id));
  const track = useOptionFlip(options.map((option) => option.id));

  return (
    <section aria-label={t("lists.wishlist.optionsTitle")}>
      <h3 className="flex min-h-11 items-center gap-2 px-1 text-xs text-muted-foreground">
        {t("lists.wishlist.optionsTitle")}
        {options.length > 0 && <span className="tabular-nums text-muted-foreground/60 light:text-muted-foreground">{options.length}</span>}
      </h3>
      <p className="px-1 pb-2 text-xs text-muted-foreground/80 light:text-muted-foreground">{t("lists.wishlist.optionsHint")}</p>
      <ul className="-mx-4 flex snap-x snap-proximity scroll-px-4 items-start gap-3 overflow-x-auto px-4 pt-1 pb-3 [scrollbar-width:thin]">
        {options.map((option) => (
          <OptionCard key={option.id} option={option} options={options} color={color} liRef={(el) => track(option.id, el)} />
        ))}
        <AddOption itemId={item.id} />
      </ul>
    </section>
  );
}
