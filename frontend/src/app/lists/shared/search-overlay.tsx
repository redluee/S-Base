"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Search, X } from "lucide-react";
import { t } from "@/lib/lang";
import { CategoryIcon } from "@/components/motion/category-icon";
import { useFocusTrap } from "@/components/motion/use-focus-trap";
import { useLists } from "../lists-context";
import { searchAll, type SearchHit } from "../engine/search";
import { displayTitle } from "./parsers";
import { listColor } from "./list-theme";

interface Props {
  open: boolean;
  onClose: () => void;
  onPick: (hit: SearchHit) => void;
}

export function SearchOverlay({ open, onClose, onPick }: Props) {
  if (!open) return null;
  return <Overlay onClose={onClose} onPick={onPick} />;
}

function Overlay({ onClose, onPick }: Omit<Props, "open">) {
  const { index } = useLists();
  const [query, setQuery] = useState("");
  const [active, setActive] = useState(0);
  const input = useRef<HTMLInputElement>(null);
  const root = useRef<HTMLDivElement>(null);
  const groups = useMemo(() => searchAll(index, query), [index, query]);
  const hits = groups.flatMap((group) => group.hits);

  useFocusTrap(root);
  useEffect(() => input.current?.focus(), []);

  const pick = (hit: SearchHit | undefined) => {
    if (hit) onPick(hit);
  };

  return (
    <div ref={root} tabIndex={-1} className="fixed outline-none inset-0 z-[60] flex flex-col bg-background motion-safe:animate-[todo-fade-up_200ms_cubic-bezier(0.23,1,0.32,1)]" role="dialog" aria-modal="true" aria-label={t("lists.search.title")}>
      <div className="mx-auto flex w-full max-w-[640px] items-center gap-2 px-4 pt-4 lg:max-w-[880px]">
        <Search className="size-5 shrink-0 text-muted-foreground" aria-hidden="true" />
        <input
          ref={input}
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setActive(0);
          }}
          onKeyDown={(e) => {
            if (e.key === "Escape") onClose();
            else if (e.key === "ArrowDown") {
              e.preventDefault();
              setActive((i) => Math.min(hits.length - 1, i + 1));
            } else if (e.key === "ArrowUp") {
              e.preventDefault();
              setActive((i) => Math.max(0, i - 1));
            } else if (e.key === "Enter") pick(hits[active]);
          }}
          placeholder={t("lists.search.placeholder")}
          aria-label={t("lists.search.placeholder")}
          role="combobox"
          aria-expanded={hits.length > 0}
          aria-controls="lists-search-results"
          aria-activedescendant={hits[active] ? `search-${hits[active].kind}-${hits[active].id}` : undefined}
          autoComplete="off"
          className="min-h-12 min-w-0 flex-1 bg-transparent large-field text-lg text-foreground outline-none placeholder:text-muted-foreground"
        />
        <button type="button" onClick={onClose} aria-label={t("lists.search.close")} className="flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand">
          <X className="size-5" aria-hidden="true" />
        </button>
      </div>
      <div id="lists-search-results" role={hits.length > 0 ? "listbox" : undefined} aria-label={t("lists.search.title")} className="mx-auto w-full max-w-[640px] flex-1 overflow-y-auto overscroll-contain px-4 pt-2 pb-10 lg:max-w-[880px]">
        {query.trim() && groups.length === 0 && <p className="pt-8 text-center text-sm text-muted-foreground">{t("lists.search.none")}</p>}
        {!query.trim() && <p className="pt-8 text-center text-sm text-muted-foreground">{t("lists.search.hint")}</p>}
        {groups.map((group) => (
          <section key={group.list.id} role="group" className="pt-4" aria-label={group.list.name}>
            <h2 aria-hidden="true" className="flex items-center gap-2 px-1 pb-1 text-xs font-medium text-muted-foreground">
              <CategoryIcon icon={group.list.icon} color={listColor(group.list)} className="size-3.5" />
              {group.list.name}
            </h2>
            <ul role="presentation" className="flex flex-col">
              {group.hits.map((hit) => {
                const isActive = hits[active] === hit;
                const item = hit.kind === "item" ? index.item(hit.id) : undefined;
                return (
                  <li key={`${hit.kind}-${hit.id}`} role="option" id={`search-${hit.kind}-${hit.id}`} aria-selected={isActive}>
                    <button
                      type="button"
                      onClick={() => pick(hit)}
                      onMouseMove={() => setActive(hits.indexOf(hit))}
                      className={`flex min-h-12 w-full items-center gap-3 rounded-xl px-3 text-left focus-visible:outline-2 focus-visible:outline-brand ${isActive ? "bg-foreground/[0.08]" : ""}`}
                    >
                      <span className="min-w-0 flex-1 truncate text-[15px] text-foreground">{item ? displayTitle(item) : hit.title}</span>
                      <span className="shrink-0 text-xs text-muted-foreground">
                        {hit.detail ?? t(`lists.search.kind.${hit.kind}`)}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </section>
        ))}
      </div>
    </div>
  );
}
