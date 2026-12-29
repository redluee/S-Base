"use client";

import { useEffect, useRef } from "react";
import { browserNavigation, type GoingBack } from "./way-back";

/** Gets a way to go on after all, and says whether the page has to stay for now. */
type OnBack = (goOn: () => void) => boolean;

/** Who is asked, the window on top last. */
const asked: { current: OnBack }[] = [];

function onNavigate(event: GoingBack) {
  const top = asked.at(-1);
  if (!top || event.navigationType !== "traverse" || !event.cancelable) return;
  const { pathname, search } = new URL(event.destination.url);
  if (pathname === location.pathname && search === location.search) return;
  const goOn = () => void browserNavigation()?.traverseTo(event.destination.key);
  if (top.current(goOn)) event.preventDefault();
}

/**
 * For what has to happen before the back button of the browser leaves the page, also after a swipe or a long press.
 * Only the one that asked last is told. An older browser just goes back.
 */
export function useBackButton(onBack: OnBack) {
  const latest = useRef(onBack);
  useEffect(() => {
    latest.current = onBack;
  });
  useEffect(() => {
    if (asked.length === 0) browserNavigation()?.addEventListener("navigate", onNavigate);
    asked.push(latest);
    return () => {
      asked.splice(asked.indexOf(latest), 1);
      if (asked.length === 0) browserNavigation()?.removeEventListener("navigate", onNavigate);
    };
  }, []);
}
