"use client";

import { CalendarDays, Clock, FolderOpen, ListChecks, PenLine } from "lucide-react";
import { type ReactNode, useState, useSyncExternalStore } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Capture } from "./capture";
import { ConflictSheet } from "./conflict-sheet";
import { DayView } from "./day-view";
import { FailedButton, FailedSheet } from "./failed-sheet";
import { useNotesStore } from "./engine/use-notes-store";
import { NextScreen } from "./next-view";
import { readStored, type Screen, subscribeNothing, writeStored } from "./screen-state";
import { Spaces } from "./spaces";
import { NotesStoreContext, useStore } from "./store-context";
import { Timeline } from "./timeline";
import { filterContext, filterKey, parseFilterKey, type TimelineFilter } from "./timeline-helpers";
import { useShortcuts } from "./use-shortcuts";
import { shortcutKey } from "./shortcuts";
import { focusRing, SyncIndicator, Toast, type ToastState } from "./ui";

export function NotesProvider({ userId, children }: { userId: number; children: ReactNode }) {
  const store = useNotesStore(userId);
  return <NotesStoreContext.Provider value={store}>{children}</NotesStoreContext.Provider>;
}

const NAV: { screen: Screen; icon: typeof Clock }[] = [
  { screen: "capture", icon: PenLine },
  { screen: "timeline", icon: Clock },
  { screen: "next", icon: ListChecks },
  { screen: "spaces", icon: FolderOpen },
  { screen: "day", icon: CalendarDays },
];

function Shell({ initialScreen }: { initialScreen: Screen }) {
  const store = useStore();
  const [screen, setScreen] = useState<Screen>(initialScreen);
  const stored = useSyncExternalStore(subscribeNothing, () => readStored("notes.filter"), () => null);
  const [chosen, setFilter] = useState<TimelineFilter | null>(null);
  const filter = chosen ?? parseFilterKey(stored);
  const [toast, setToast] = useState<ToastState | null>(null);
  const [conflict, setConflict] = useState<string | null>(null);
  const [showFailed, setShowFailed] = useState(false);

  const go = (next: Screen) => {
    setScreen(next);
    const url = new URL(window.location.href);
    url.searchParams.set("screen", next);
    window.history.replaceState(null, "", url);
  };
  const { hints, toggleHints } = useShortcuts(go);
  const changeFilter = (next: TimelineFilter) => {
    setFilter(next);
    writeStored("notes.filter", filterKey(next));
  };

  return (
    <div className="md:flex md:min-h-dvh">
      <nav
        aria-label={t("notes.nav.label")}
        className="fixed inset-x-0 bottom-0 z-40 flex border-t border-border bg-background pb-[env(safe-area-inset-bottom)] md:sticky md:top-0 md:h-dvh md:w-52 md:flex-col md:gap-1 md:border-t-0 md:border-r md:p-3"
      >
        <h1 className="hidden px-3 py-2 font-display text-xl md:block">{t("notes.title")}</h1>
        {NAV.map(({ screen: s, icon: Icon }) => (
          <button
            key={s}
            type="button"
            aria-current={s === screen ? "page" : undefined}
            onClick={() => go(s)}
            className={cn(
              "flex min-h-14 flex-1 flex-col items-center justify-center gap-0.5 text-[11px] md:min-h-11 md:flex-none md:flex-row md:justify-start md:gap-3 md:rounded-lg md:px-3 md:text-sm",
              focusRing,
              s === screen ? "text-brand md:bg-foreground/[0.08]" : "text-muted-foreground hover:text-foreground",
            )}
          >
            <Icon className="size-5 md:size-4" aria-hidden="true" />
            {t(`notes.nav.${s}`)}
            {hints ? (
              <kbd className="hidden rounded border border-border px-1.5 text-xs text-muted-foreground md:ml-auto md:inline">
                {shortcutKey(s)}
              </kbd>
            ) : null}
          </button>
        ))}
        <div className="hidden md:mt-auto md:block">
          {hints ? (
            <p className="px-3 pb-2 text-xs leading-5 text-muted-foreground">
              <span className="block font-medium">{t("notes.shortcuts.title")}</span>
              <kbd>n</kbd> {t("notes.shortcuts.capture")}
              <br />
              <kbd>1</kbd>-<kbd>5</kbd> {t("notes.shortcuts.screens")}
              <br />
              <kbd>?</kbd> {t("notes.shortcuts.toggle")}
            </p>
          ) : null}
          <button
            type="button"
            onClick={toggleHints}
            className="min-h-11 w-full rounded-lg px-3 text-left text-xs text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
          >
            {hints ? t("notes.shortcuts.hide") : t("notes.shortcuts.show")}
          </button>
          <div className="flex items-center">
            <SyncIndicator store={store} />
            <FailedButton onOpen={() => setShowFailed(true)} />
          </div>
        </div>
      </nav>
      <div className="mx-auto w-full max-w-3xl px-4 pt-2 pb-[calc(96px+env(safe-area-inset-bottom))] md:pb-8">
        <header className="flex items-center justify-between md:hidden">
          <h1 className="font-display text-lg">{t(`notes.nav.${screen}`)}</h1>
          <div className="flex items-center">
            <SyncIndicator store={store} />
            <FailedButton onOpen={() => setShowFailed(true)} />
          </div>
        </header>
        {screen === "capture" ? <Capture defaultContext={filterContext(filter, store.items)} onToast={setToast} /> : null}
        {screen === "timeline" ? (
          <Timeline filter={filter} onFilter={changeFilter} onToast={setToast} onConflict={setConflict} />
        ) : null}
        {screen === "next" ? <NextScreen /> : null}
        {screen === "spaces" ? <Spaces /> : null}
        {screen === "day" ? <DayView onToast={setToast} onConflict={setConflict} /> : null}
      </div>
      <Toast toast={toast} onClose={() => setToast(null)} />
      {showFailed ? <FailedSheet onClose={() => setShowFailed(false)} /> : null}
      {conflict ? <ConflictSheet id={conflict} onClose={() => setConflict(null)} /> : null}
    </div>
  );
}

export function NotesClient({ userId, initialScreen }: { userId: number; initialScreen: Screen }) {
  return (
    <div>
      <NotesProvider userId={userId}>
        <Shell initialScreen={initialScreen} />
      </NotesProvider>
    </div>
  );
}
