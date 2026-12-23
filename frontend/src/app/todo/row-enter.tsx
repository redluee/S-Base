"use client";

import { useLayoutEffect, useRef, type ReactNode, type RefObject } from "react";
import { EASE_OUT, SPRING_EASING } from "@/components/motion/choreography";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { flyIntoRow, LAUNCH_MS, takeLaunch } from "./task-launch";

const OPEN_MS = 340;
const RISE_MS = 380;
const RISE_DELAY_MS = 70;
const GLOW_MS = 1100;

interface RowEnterProps {
  readyRef: RefObject<boolean>;
  launchKey: string;
  skip: boolean;
  color: string;
  children: ReactNode;
}

export function RowEnter({ readyRef, launchKey, skip, color, children }: RowEnterProps) {
  const outer = useRef<HTMLDivElement>(null);
  const inner = useRef<HTMLDivElement>(null);
  const glow = useRef<HTMLSpanElement>(null);
  const skipRef = useRef(skip);
  const launchKeyRef = useRef(launchKey);
  const entered = useRef(false);

  useLayoutEffect(() => {
    const box = outer.current;
    if (entered.current) return;
    if (!readyRef.current || skipRef.current || !box) {
      entered.current = true;
      return;
    }
    const markEntered = () => {
      entered.current = true;
    };
    const launch = takeLaunch(launchKeyRef.current);
    if (prefersReducedMotion()) {
      const fade = box.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 200, easing: EASE_OUT });
      fade.onfinish = markEntered;
      return () => fade.cancel();
    }
    const height = box.offsetHeight;
    const content = inner.current;
    if (launch && content) {
      const surface = box.closest(".bg-card");
      const background = surface ? getComputedStyle(surface).backgroundColor : "transparent";
      const flight = flyIntoRow(launch, content, height, background);
      const open = box.animate([{ height: "0px" }, { height: `${height}px` }], { duration: OPEN_MS, easing: EASE_OUT });
      open.onfinish = markEntered;
      const landing = [
        open,
        content.animate([{ opacity: 0 }, { opacity: 0 }], { duration: LAUNCH_MS }),
        glow.current?.animate([{ opacity: 0.16 }, { opacity: 0 }], {
          duration: GLOW_MS,
          delay: LAUNCH_MS,
          easing: "ease-out",
          fill: "backwards",
        }),
      ];
      return () => {
        for (const animation of [...flight, ...landing]) animation?.cancel();
      };
    }
    const open = box.animate([{ height: "0px" }, { height: `${height}px` }], { duration: OPEN_MS, easing: EASE_OUT });
    open.onfinish = markEntered;
    const animations = [
      open,
      inner.current?.animate(
        [
          { opacity: 0, transform: "translateY(-10px) scale(0.97)" },
          { opacity: 1, transform: "translateY(0) scale(1)" },
        ],
        { duration: RISE_MS, delay: RISE_DELAY_MS, easing: SPRING_EASING, fill: "backwards" },
      ),
      glow.current?.animate([{ opacity: 0.16 }, { opacity: 0.16, offset: 0.3 }, { opacity: 0 }], {
        duration: GLOW_MS,
        delay: RISE_DELAY_MS,
        easing: "ease-out",
        fill: "backwards",
      }),
    ];
    return () => {
      for (const animation of animations) animation?.cancel();
    };
  }, [readyRef]);

  return (
    <div ref={outer} className="relative overflow-hidden">
      <span
        ref={glow}
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 opacity-0"
        style={{ backgroundColor: color }}
      />
      <div ref={inner} className="relative">
        {children}
      </div>
    </div>
  );
}
