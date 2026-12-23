"use client";

import { CloudOff, Plus, Search } from "lucide-react";
import { t } from "@/lib/lang";
import { originFrom } from "@/components/motion/sheet-morph";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { FabBar } from "../shared/fab-bar";
import { iconButton } from "../shared/list-theme";
import { EmptyState } from "./empty-state";
import { Wall } from "./wall";

export function Home() {
  const { index, status, offline, pending, actions } = useLists();
  const ui = useListsUi();

  return (
    <div className="relative mx-auto flex min-h-[calc(100dvh-4rem)] w-full max-w-[640px] flex-col px-4 pt-4 pb-32 lg:max-w-[880px] xl:max-w-[1100px]">
      <header className="flex items-center justify-between gap-2 pt-1">
        <h1 className="font-display text-2xl tracking-tight text-foreground sm:text-3xl">{t("lists.title")}</h1>
        <div className="flex shrink-0 items-center">
          {(offline || pending) && (
            <span className="flex size-11 items-center justify-center text-muted-foreground" title={t("lists.header.offline")}>
              <CloudOff className="size-4" aria-label={t("lists.header.offline")} />
            </span>
          )}
          {index.lists.length > 0 && (
            <button type="button" className={iconButton} onClick={ui.openSearch} aria-label={t("lists.search.open")} title={t("lists.search.openHint")}>
              <Search className="size-5" aria-hidden="true" />
            </button>
          )}
        </div>
      </header>

      <div className="mt-5">
        {status === "loading" && (
          <p role="status" className="mt-8 text-center text-sm text-muted-foreground">
            {t("lists.loading")}
          </p>
        )}
        {status === "error" && (
          <div className="mt-8 flex flex-col items-center gap-3 text-center">
            <p className="text-sm text-muted-foreground">{t("lists.loadFailed")}</p>
            <button type="button" onClick={() => void actions.refresh()} className="min-h-11 rounded-full bg-foreground/[0.06] px-4 text-sm text-foreground ring-1 ring-foreground/10 focus-visible:outline-2 focus-visible:outline-brand">
              {t("lists.retry")}
            </button>
          </div>
        )}
        {status === "ready" && (index.lists.length === 0 ? <EmptyState /> : <Wall />)}
      </div>

      <FabBar className="max-w-[640px] lg:max-w-[880px] xl:max-w-[1100px]">
        {status === "ready" && (
          <button
            type="button"
            onClick={(e) => ui.openListSheet(null, originFrom(e.currentTarget, getComputedStyle(e.currentTarget).backgroundColor))}
            aria-label={t("lists.new")}
            className="pointer-events-auto flex size-14 items-center justify-center rounded-full bg-brand text-zinc-900 transition-[scale] duration-150 active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
          >
            <Plus className="size-6" />
          </button>
        )}
      </FabBar>
    </div>
  );
}
