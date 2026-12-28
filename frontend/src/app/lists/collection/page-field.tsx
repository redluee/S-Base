"use client";

import { useEffect, useRef, useState } from "react";
import { LIST_PAGE_MAX } from "@backend/shared/lists";
import type { ListItem } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";
import { parsePage } from "./collection-logic";

export function PageField({ item }: { item: ListItem }) {
  const { actions } = useLists();
  const saved = item.page ?? null;
  const [draft, setDraft] = useState<string | null>(null);

  const commit = () => {
    if (draft === null) return;
    const next = parsePage(draft);
    setDraft(null);
    if (next !== saved) actions.patch("items", item.id, { page: next });
  };

  const commitRef = useRef(commit);
  useEffect(() => {
    commitRef.current = commit;
  });
  useEffect(() => () => commitRef.current(), []);

  return (
    <label className="block">
      <span className="mb-1 block text-xs font-medium text-muted-foreground">{t("lists.collection.card.page")}</span>
      <input
        value={draft ?? saved ?? ""}
        inputMode="numeric"
        enterKeyHint="done"
        autoComplete="off"
        maxLength={String(LIST_PAGE_MAX).length}
        placeholder={t("lists.collection.card.pagePlaceholder")}
        onChange={(e) => setDraft(e.target.value.replace(/\D/g, ""))}
        onBlur={commit}
        onKeyDown={(e) => {
          if (e.key !== "Enter") return;
          e.preventDefault();
          e.currentTarget.blur();
        }}
        className="min-h-11 w-full rounded-lg bg-foreground/[0.06] px-3 text-sm text-foreground tabular-nums outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
      />
    </label>
  );
}
