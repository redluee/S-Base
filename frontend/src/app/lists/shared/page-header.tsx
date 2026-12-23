"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { ArrowLeft, CloudOff, Ellipsis, Pencil, Search, Users } from "lucide-react";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CategoryTile } from "@/components/motion/category-icon";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { iconButton, listColor } from "./list-theme";

interface Props {
  list: SList;
  actions?: ReactNode;
  subtitle?: ReactNode;
}

const menuItem =
  "flex min-h-11 w-full items-center gap-3 px-4 text-left text-sm text-foreground hover:bg-foreground/[0.06] focus-visible:bg-foreground/[0.06] focus-visible:outline-none";

export function PageHeader({ list, actions, subtitle }: Props) {
  const ui = useListsUi();
  const { offline, pending } = useLists();
  const [menu, setMenu] = useState(false);
  const wrap = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!menu) return;
    const onPointer = (e: PointerEvent) => {
      if (e.target instanceof Node && !wrap.current?.contains(e.target)) setMenu(false);
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      e.stopPropagation();
      setMenu(false);
      trigger.current?.focus();
    };
    document.addEventListener("pointerdown", onPointer);
    document.addEventListener("keydown", onKey, true);
    return () => {
      document.removeEventListener("pointerdown", onPointer);
      document.removeEventListener("keydown", onKey, true);
    };
  }, [menu]);

  const color = listColor(list);
  const choose = (action: () => void) => {
    setMenu(false);
    action();
  };

  return (
    <header className="flex items-center gap-1 pt-1">
      <button type="button" className={cn(iconButton, "-ml-2")} onClick={ui.closeList} aria-label={t("lists.header.back")}>
        <ArrowLeft className="size-5" aria-hidden="true" />
      </button>
      <CategoryTile icon={list.icon} color={color} />
      <div className="ml-2 min-w-0 flex-1">
        <h1 className="truncate font-display text-xl tracking-tight text-foreground sm:text-2xl">{list.name}</h1>
        {subtitle && <div className="truncate text-xs text-muted-foreground">{subtitle}</div>}
      </div>
      <div className="flex shrink-0 items-center">
        {(offline || pending) && (
          <span className="flex size-11 items-center justify-center text-muted-foreground" title={t("lists.header.offline")}>
            <CloudOff className="size-4" aria-label={t("lists.header.offline")} />
          </span>
        )}
        {actions}
        <div ref={wrap} className="relative">
          <button
            ref={trigger}
            type="button"
            className={iconButton}
            aria-label={t("lists.header.menu")}
            aria-haspopup="menu"
            aria-expanded={menu}
            onClick={() => setMenu((open) => !open)}
          >
            <Ellipsis className="size-5" aria-hidden="true" />
          </button>
          {menu && (
            <div
              role="menu"
              aria-label={t("lists.header.menu")}
              className="absolute top-full right-0 z-30 mt-1 w-56 origin-top-right overflow-hidden rounded-xl bg-popover py-1 ring-1 ring-foreground/10 motion-safe:animate-[todo-fade-up_160ms_cubic-bezier(0.23,1,0.32,1)]"
            >
              <button type="button" role="menuitem" className={menuItem} onClick={() => choose(() => ui.openListSheet(list.id))}>
                <Pencil className="size-4 text-muted-foreground" aria-hidden="true" />
                {t("lists.header.edit")}
              </button>
              <button type="button" role="menuitem" className={menuItem} onClick={() => choose(() => ui.openGroups(list.id))}>
                <Users className="size-4 text-muted-foreground" aria-hidden="true" />
                {t(`lists.groups.title.${list.kind}`)}
              </button>
              <button type="button" role="menuitem" className={menuItem} onClick={() => choose(ui.openSearch)}>
                <Search className="size-4 text-muted-foreground" aria-hidden="true" />
                {t("lists.search.open")}
                <kbd className="ml-auto hidden rounded-md bg-foreground/[0.06] px-1.5 py-0.5 font-sans text-[11px] text-muted-foreground sm:inline-block">/</kbd>
              </button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}
