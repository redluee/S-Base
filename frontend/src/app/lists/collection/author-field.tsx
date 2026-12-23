"use client";

import { useEffect, useRef, useState } from "react";
import { LIST_AUTHOR_MAX, normalizeLine } from "@backend/shared/lists";
import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";

export function AuthorField({ item }: { item: ListItem }) {
  const { actions } = useLists();
  const [draft, setDraft] = useState(item.author ?? "");
  const focused = useRef(false);

  useEffect(() => {
    if (!focused.current) setDraft(item.author ?? "");
  }, [item.author]);

  const commit = () => {
    const next = normalizeLine(draft);
    setDraft(next);
    if (next !== (item.author ?? "")) actions.patch("items", item.id, { author: next || null });
  };

  return (
    <label className="block">
      <span className="mb-1 block text-xs font-medium text-muted-foreground">{t("lists.collection.card.author")}</span>
      <input
        value={draft}
        maxLength={LIST_AUTHOR_MAX}
        autoComplete="off"
        placeholder={t("lists.collection.card.authorPlaceholder")}
        onFocus={() => (focused.current = true)}
        onChange={(e) => setDraft(e.target.value)}
        onBlur={() => {
          focused.current = false;
          commit();
        }}
        onKeyDown={(e) => {
          if (e.key !== "Enter") return;
          e.preventDefault();
          e.currentTarget.blur();
        }}
        className="min-h-11 w-full rounded-lg bg-foreground/[0.06] px-3 text-sm text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
      />
    </label>
  );
}
