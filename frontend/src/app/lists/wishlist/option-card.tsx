"use client";

import { useState } from "react";
import { Ban, Check, ChevronDown, Trash2, Undo2 } from "lucide-react";
import type { OptionVerdict } from "@backend/shared/lists";
import type { ListOption } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useLists } from "../lists-context";
import { ImageField } from "../shared/fields/image-field";
import { LinkField } from "../shared/fields/link-field";
import { NotesField } from "../shared/fields/notes-field";
import { Photo } from "../shared/fields/photo";
import { TitleField } from "../shared/fields/title-field";
import { tint } from "../shared/list-theme";
import { domainOf } from "../shared/parsers";
import { formatPrice } from "../shared/price";
import { PriceInput } from "./price-input";
import { optionLook, type OptionLook } from "./wishlist-options";
import { resolvePrice } from "./wishlist-price";

interface Props {
  option: ListOption;
  options: ListOption[];
  color: string;
  liRef: (el: HTMLLIElement | null) => void;
}

const action =
  "flex min-h-11 flex-1 items-center justify-center gap-1.5 rounded-lg px-2 text-[13px] font-medium transition-[background-color,color,scale] duration-150 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand";

const TITLE_CLASS =
  "min-h-11 min-w-0 flex-1 resize-none bg-transparent py-2 text-[15px] leading-6 font-medium text-pretty outline-none field-sizing-content";

export function OptionCard({ option, options, color, liRef }: Props) {
  const { actions } = useLists();
  const [details, setDetails] = useState(false);
  const [bad, setBad] = useState(false);
  const look: OptionLook = optionLook(option, options);
  const set = (verdict: OptionVerdict) => actions.patch("options", option.id, { verdict });
  const domain = domainOf(option.url);

  return (
    <li
      ref={liRef}
      className={cn(
        "flex w-[252px] shrink-0 snap-start flex-col gap-2 rounded-xl bg-foreground/[0.04] p-3 transition-[opacity,box-shadow,background-color] duration-300 motion-reduce:transition-none",
        look !== "chosen" && "ring-1 ring-foreground/[0.06]",
        (look === "dimmed" || look === "rejected") && "opacity-55 light:opacity-85",
      )}
      style={look === "chosen" ? { boxShadow: `0 0 0 2px ${color}`, backgroundColor: tint(color, 10) } : undefined}
      aria-label={option.title}
    >
      {option.imageUrl && !details && <Photo url={option.imageUrl} label={option.title} className="aspect-[16/10] w-full rounded-lg" />}
      <div className="flex items-start gap-1">
        {look === "chosen" && (
          <span className="mt-3 flex size-4 shrink-0 items-center justify-center rounded-full text-zinc-900" style={{ backgroundColor: color }}>
            <Check className="size-3" strokeWidth={3} aria-label={t("lists.wishlist.chosen")} />
          </span>
        )}
        <TitleField
          value={option.title}
          label={t("lists.wishlist.optionTitle")}
          onSave={(title) => actions.patch("options", option.id, { title })}
          className={cn(TITLE_CLASS, look === "rejected" ? "text-muted-foreground line-through" : "text-foreground")}
        />
        <button
          type="button"
          aria-label={t("lists.wishlist.optionDelete", { title: option.title })}
          onClick={() => actions.remove("options", option.id)}
          className="flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-red-400 focus-visible:outline-2 focus-visible:outline-brand"
        >
          <Trash2 className="size-4" aria-hidden="true" />
        </button>
      </div>
      <PriceInput
        value={option.priceCents}
        label={t("lists.wishlist.price")}
        invalid={bad}
        onCommit={(text) => {
          const result = resolvePrice(text, "");
          setBad(!result.ok);
          if (result.ok && result.priceCents !== option.priceCents) actions.patch("options", option.id, { priceCents: result.priceCents });
        }}
      />
      {option.priceCents !== null && <span className="sr-only">{formatPrice(option.priceCents)}</span>}
      <div className="flex gap-1">
        {option.verdict === "chosen" ? (
          <button type="button" className={cn(action, "bg-foreground/[0.08] text-foreground")} onClick={() => set("open")}>
            <Undo2 className="size-4" aria-hidden="true" />
            {t("lists.wishlist.unchoose")}
          </button>
        ) : (
          <button
            type="button"
            className={cn(action, "text-zinc-900")}
            style={{ backgroundColor: color }}
            onClick={() => set("chosen")}
          >
            <Check className="size-4" aria-hidden="true" />
            {t("lists.wishlist.choose")}
          </button>
        )}
        {option.verdict !== "chosen" && (
          <button type="button" className={cn(action, "bg-foreground/[0.06] text-foreground hover:bg-foreground/10")} onClick={() => set(option.verdict === "rejected" ? "open" : "rejected")}>
            {option.verdict === "rejected" ? <Undo2 className="size-4" aria-hidden="true" /> : <Ban className="size-4" aria-hidden="true" />}
            {t(option.verdict === "rejected" ? "lists.wishlist.restore" : "lists.wishlist.reject")}
          </button>
        )}
      </div>
      <button
        type="button"
        aria-expanded={details}
        onClick={() => setDetails((value) => !value)}
        className="flex min-h-11 items-center gap-1.5 rounded-lg px-1 text-left text-xs text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
      >
        <ChevronDown className={cn("size-4 transition-transform duration-200 motion-reduce:transition-none", details && "rotate-180")} aria-hidden="true" />
        <span className="min-w-0 flex-1 truncate">{[t("lists.wishlist.details"), domain, option.note.trim() && t("lists.wishlist.hasNote")].filter(Boolean).join(" · ")}</span>
      </button>
      {details && (
        <div className="space-y-2">
          <LinkField id={option.id} url={option.url} onSave={(url) => actions.patch("options", option.id, { url })} />
          <NotesField value={option.note} label={t("lists.wishlist.optionNote")} onSave={(note) => actions.patch("options", option.id, { note })} />
          <ImageField id={option.id} imageUrl={option.imageUrl} label={option.title} />
        </div>
      )}
    </li>
  );
}
