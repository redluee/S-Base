"use client";

import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { t } from "@/lib/lang";
import { bottomGap } from "./lib/finance-viewport";
import { financeTabs, type FinanceTab } from "./lib/finance-tabs";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

const icons: Record<FinanceTab, string> = {
  overview: "M3 17l5-6 4 4 9-10",
  activity: "M4 6h16M4 12h16M4 18h10",
  subscriptions: "M4.4 10.4A7.8 7.8 0 0 1 18.4 7M19 3v4.5h-4.5M19.6 13.6A7.8 7.8 0 0 1 5.6 17M5 21v-4.5h4.5",
  accounts: "M3 6h18v13H3ZM3 10.5h18",
  settings: "M4 7h9M17 7h3M15 4.5v5M4 17h3M11 17h9M9 14.5v5",
};

/**
 * Lift that keeps a bottom-fixed element inside the visible viewport. Mobile browsers can leave fixed
 * elements against a stale, taller viewport after a tab change scrolls to the top, until the next scroll.
 */
function useBottomGap(current: FinanceTab): number {
  const [gap, setGap] = useState(0);
  useEffect(() => {
    const viewport = window.visualViewport;
    if (!viewport) return;
    const measure = () => setGap(bottomGap(window.innerHeight, viewport.height, viewport.offsetTop, viewport.scale));
    let frames = 0;
    let frame = requestAnimationFrame(function settle() {
      measure();
      if (++frames < 30) frame = requestAnimationFrame(settle);
    });
    viewport.addEventListener("resize", measure);
    viewport.addEventListener("scroll", measure);
    window.addEventListener("scroll", measure, { passive: true });
    return () => {
      cancelAnimationFrame(frame);
      viewport.removeEventListener("resize", measure);
      viewport.removeEventListener("scroll", measure);
      window.removeEventListener("scroll", measure);
    };
  }, [current]);
  return gap;
}

/** Floating pill navigation with a sliding green indicator. Fixed to the bottom on every width, portalled to the body. */
export function BottomNav({ current, onSelect }: { current: FinanceTab; onSelect: (tab: FinanceTab) => void }) {
  const index = financeTabs.indexOf(current);
  const gap = useBottomGap(current);
  const [host, setHost] = useState<HTMLElement | null>(null);
  useEffect(() => {
    const frame = requestAnimationFrame(() => setHost(document.body));
    return () => cancelAnimationFrame(frame);
  }, []);
  if (!host) return null;
  return createPortal(
    <nav
      data-fin=""
      aria-label={t("finance.navigation")}
      style={gap ? { translate: `0 ${-gap}px` } : undefined}
      className="pointer-events-none fixed inset-x-0 bottom-[calc(16px+env(safe-area-inset-bottom))] z-40 flex justify-center px-2 font-fin-sans min-[360px]:px-4"
    >
      <div className="pointer-events-auto relative grid w-full max-w-[480px] grid-cols-5 rounded-full bg-fin-glass p-1.5 shadow-fin-nav backdrop-blur-[14px]">
        <div
          aria-hidden="true"
          style={{ transform: `translateX(${index * 100}%)` }}
          className="absolute inset-y-1.5 left-1.5 w-[calc((100%-12px)/5)] rounded-[18px] bg-fin-accent transition-transform duration-560 ease-fin-slide"
        />
        {financeTabs.map((tab) => (
          <NavButton key={tab} tab={tab} active={tab === current} onSelect={() => onSelect(tab)} />
        ))}
      </div>
    </nav>,
    host,
  );
}

function NavButton({ tab, active, onSelect }: { tab: FinanceTab; active: boolean; onSelect: () => void }) {
  const press = usePress();
  return (
    <button
      type="button"
      aria-current={active ? "page" : undefined}
      onClick={onSelect}
      {...mergePress(press, {})}
      className={cx(
        "fin-press fin-focus relative z-10 flex h-[54px] min-w-0 cursor-pointer flex-col items-center justify-center gap-[3px] rounded-full",
        active ? "text-fin-accent-ink" : "text-fin-subtle",
      )}
    >
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2.3} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" className="size-5">
        <path d={icons[tab]} />
      </svg>
      <span className="text-fin-nav font-semibold whitespace-nowrap">{t(`finance.nav.${tab}`)}</span>
    </button>
  );
}
