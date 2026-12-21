"use client";

import { CalendarDays, Clock, FolderOpen, ListChecks, PenLine } from "lucide-react";
import { type ReactNode, useState, useSyncExternalStore } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Capture } from "./capture";
import { ConflictSheet } from "./conflict-sheet";
import { DayView } from "./day-view";
import { useNotesStore } from "./engine/use-notes-store";
import { NextScreen } from "./next-view";
import { readStored, type Screen, subscribeNothing, writeStored } from "./screen-state";
import { Spaces } from "./spaces";
import { NotesStoreContext, useStore } from "./store-context";
import { Timeline } from "./timeline";
import { filterContext, filterKey, parseFilterKey, type TimelineFilter } from "./timeline-helpers";
import { SyncIndicator, Toast, type ToastState } from "./ui";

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

  const go = (next: Screen) => {
    setScreen(next);
    const url = new URL(window.location.href);
    url.searchParams.set("screen", next);
    window.history.replaceState(null, "", url);
  };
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
              s === screen ? "text-brand md:bg-foreground/[0.08]" : "text-muted-foreground hover:text-foreground",
            )}
          >
            <Icon className="size-5 md:size-4" aria-hidden="true" />
            {t(`notes.nav.${s}`)}
          </button>
        ))}
        <div className="hidden md:mt-auto md:block">
          <SyncIndicator store={store} />
        </div>
      </nav>
      <main className="mx-auto w-full max-w-3xl px-4 pt-2 pb-[calc(96px+env(safe-area-inset-bottom))] md:pb-8">
        <header className="flex items-center justify-between md:hidden">
          <h1 className="font-display text-lg">{t(`notes.nav.${screen}`)}</h1>
          <SyncIndicator store={store} />
        </header>
        {screen === "capture" ? <Capture defaultContext={filterContext(filter, store.items)} /> : null}
        {screen === "timeline" ? (
          <Timeline filter={filter} onFilter={changeFilter} onToast={setToast} onConflict={setConflict} />
        ) : null}
        {screen === "next" ? <NextScreen /> : null}
        {screen === "spaces" ? <Spaces /> : null}
        {screen === "day" ? <DayView onToast={setToast} onConflict={setConflict} /> : null}
      </main>
      <Toast toast={toast} onClose={() => setToast(null)} />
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
