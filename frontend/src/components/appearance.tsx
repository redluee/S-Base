"use client";

import {
  type Appearance,
  type AppearanceChange,
  mergeAppearance,
  type Scheme,
  type ThemeChoice,
} from "@backend/shared/appearance";
import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useSyncExternalStore,
} from "react";
import { api } from "@/lib/api";
import { appearanceCss } from "@/lib/appearance-css";
import { initialScheme, LIGHT_QUERY, PAGE_COLOR, THEME_COOKIE } from "@/lib/theme";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";

/** A colour picker reports every step of a drag; only where it stops is saved. */
const SAVE_DELAY_MS = 350;

interface AppearanceState {
  appearance: Appearance;
  /** What is on the screen now: `system` worked out. */
  scheme: Scheme;
  /** Shows at once and is saved a moment later. */
  change: (change: AppearanceChange) => void;
  error: string | null;
}

const AppearanceContext = createContext<AppearanceState | null>(null);

export function useAppearance(): AppearanceState {
  const state = useContext(AppearanceContext);
  if (!state) throw new Error("useAppearance needs an AppearanceProvider");
  return state;
}

function onSystemTheme(listener: () => void): () => void {
  const query = window.matchMedia(LIGHT_QUERY);
  query.addEventListener("change", listener);
  return () => query.removeEventListener("change", listener);
}

function useScheme(choice: ThemeChoice): Scheme {
  const systemIsLight = useSyncExternalStore(onSystemTheme, () => window.matchMedia(LIGHT_QUERY).matches, () => false);
  return choice === "system" ? (systemIsLight ? "light" : "dark") : initialScheme(choice);
}

const join = (first: AppearanceChange | null, next: AppearanceChange): AppearanceChange => ({
  theme: next.theme ?? first?.theme,
  accents: { ...first?.accents, ...next.accents },
});

export function AppearanceProvider({ initial, children }: { initial: Appearance; children: ReactNode }) {
  const [appearance, setAppearance] = useServerState(initial);
  const scheme = useScheme(appearance.theme);
  const css = useMemo(() => appearanceCss(appearance), [appearance]);
  const { error, report } = useActionError();
  const unsaved = useRef<AppearanceChange | null>(null);
  const timer = useRef(0);

  // No dependencies: a refresh of the page writes the attributes of the server back.
  useLayoutEffect(() => {
    const root = document.documentElement;
    root.dataset.theme = scheme;
    root.dataset.themeChoice = appearance.theme;
  });

  useEffect(() => {
    for (const meta of document.querySelectorAll<HTMLMetaElement>('meta[name="theme-color"]')) meta.content = PAGE_COLOR[scheme];
    document.cookie = `${THEME_COOKIE}=${appearance.theme}; path=/; max-age=31536000; samesite=lax`;
  }, [scheme, appearance.theme]);

  const save = useCallback(() => {
    window.clearTimeout(timer.current);
    const change = unsaved.current;
    if (!change) return;
    unsaved.current = null;
    api.appearance.change(change).catch((err) => {
      report(err, "appearance.saveError");
      api.appearance.get().then((stored) => setAppearance(unsaved.current ? mergeAppearance(stored, unsaved.current) : stored), () => {});
    });
  }, [report, setAppearance]);

  useEffect(() => {
    window.addEventListener("pagehide", save);
    return () => window.removeEventListener("pagehide", save);
  }, [save]);

  const change = useCallback(
    (next: AppearanceChange) => {
      setAppearance((current) => mergeAppearance(current, next));
      unsaved.current = join(unsaved.current, next);
      window.clearTimeout(timer.current);
      timer.current = window.setTimeout(save, SAVE_DELAY_MS);
    },
    [save, setAppearance],
  );

  const state = useMemo(() => ({ appearance, scheme, change, error }), [appearance, scheme, change, error]);
  return (
    <AppearanceContext.Provider value={state}>
      <style dangerouslySetInnerHTML={{ __html: css }} />
      {children}
    </AppearanceContext.Provider>
  );
}
