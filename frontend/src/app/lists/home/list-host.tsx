"use client";

import { useEffect, useLayoutEffect, useRef, useState } from "react";
import { MORPH_EASING, MORPH_MS, morphFrames } from "@/components/motion/sheet-morph";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { useLists } from "../lists-context";
import { ListView } from "../list-views";
import { markListOpened } from "../shared/completion";

interface Props {
  routeId: string | null;
  origin: DOMRect | null;
  onMissing: () => void;
}

interface Shown {
  id: string;
  origin: DOMRect | null;
}

const FADE_MS = 160;

function tileOf(id: string): HTMLElement | null {
  return document.querySelector<HTMLElement>(`[data-list-tile="${id}"]`);
}

function usableRect(rect: DOMRect | undefined): rect is DOMRect {
  return rect !== undefined && rect.width > 0 && rect.bottom > 0 && rect.top < window.innerHeight;
}

export function ListHost({ routeId, origin, onMissing }: Props) {
  const { index, status } = useLists();
  const [shown, setShown] = useState<Shown | null>(null);
  const [closing, setClosing] = useState(false);
  const page = useRef<HTMLDivElement>(null);
  const content = useRef<HTMLDivElement>(null);

  if (routeId && shown?.id !== routeId) {
    setShown({ id: routeId, origin });
    setClosing(false);
  } else if (routeId && closing) setClosing(false);
  else if (!routeId && shown && !closing) setClosing(true);

  const list = shown ? index.list(shown.id) : undefined;
  const missing = status === "ready" && shown !== null && !list;

  useEffect(() => {
    if (missing && routeId) onMissing();
  }, [missing, routeId, onMissing]);

  const openId = shown?.id;
  const openOrigin = shown?.origin ?? null;
  const listFound = list !== undefined;
  useLayoutEffect(() => {
    const el = page.current;
    if (!el || !openId) return;
    markListOpened();
    el.getAnimations().forEach((animation) => animation.cancel());
    if (!openOrigin || prefersReducedMotion()) {
      el.animate([{ opacity: 0 }, { opacity: 1 }], { duration: FADE_MS, easing: MORPH_EASING });
      return;
    }
    const box = { left: 0, top: 0, width: window.innerWidth, height: window.innerHeight };
    const from = { rect: openOrigin, radius: 16 };
    el.animate(morphFrames(from, box, "0px"), { duration: MORPH_MS, easing: MORPH_EASING });
    el.animate([{ backgroundColor: "var(--card)" }, { backgroundColor: "var(--sb-background)" }], { duration: MORPH_MS, easing: MORPH_EASING });
    content.current?.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 240, delay: 140, easing: MORPH_EASING, fill: "backwards" });
  }, [openId, openOrigin, listFound]);

  useLayoutEffect(() => {
    const el = page.current;
    if (!closing || !el || !openId) return;
    const rect = tileOf(openId)?.getBoundingClientRect();
    let cancelled = false;
    const finish = () => {
      if (cancelled) return;
      setShown(null);
      setClosing(false);
      tileOf(openId)?.focus({ preventScroll: true });
    };
    let done: Promise<unknown>;
    if (!usableRect(rect) || prefersReducedMotion()) {
      done = el.animate([{ opacity: 1 }, { opacity: 0 }], { duration: FADE_MS, easing: MORPH_EASING, fill: "forwards" }).finished;
    } else {
      const box = { left: 0, top: 0, width: window.innerWidth, height: window.innerHeight };
      const options = { duration: MORPH_MS * 0.8, easing: MORPH_EASING, fill: "forwards" } as const;
      content.current?.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 120, easing: MORPH_EASING, fill: "forwards" });
      el.animate([{ backgroundColor: "var(--sb-background)" }, { backgroundColor: "var(--card)" }], options);
      done = el.animate(morphFrames({ rect, radius: 16 }, box, "0px").reverse(), options).finished;
    }
    done.then(finish, () => undefined);
    return () => {
      cancelled = true;
    };
  }, [closing, openId]);

  if (!shown || !list) return null;
  return (
    <div ref={page} role="region" aria-label={list.name} className="stick-bottom fixed inset-0 z-40 overflow-y-auto overscroll-contain bg-background">
      <div ref={content} className="mx-auto w-full max-w-[640px] px-4 pt-4 pb-32 lg:max-w-[880px]">
        <ListView key={list.id} list={list} />
      </div>
    </div>
  );
}
