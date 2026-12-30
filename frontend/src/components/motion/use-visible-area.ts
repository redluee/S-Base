import { useEffect, useState } from "react";
import { isTyping } from "./platform";
import { visibleArea, type VisibleArea } from "./visible-area";

/**
 * The part of the screen above the keyboard, for a window that is fixed to the screen; null while there is no keyboard.
 * The keyboard covers fixed elements on iOS and Android, so a window at the bottom would open behind it.
 */
export function useVisibleArea(active: boolean): VisibleArea | null {
  const [area, setArea] = useState<VisibleArea | null>(null);
  useEffect(() => {
    const viewport = window.visualViewport;
    if (!active || !viewport) return;
    const update = () => {
      const next = isTyping() ? visibleArea(document.documentElement.clientHeight, viewport) : null;
      setArea((current) => (current?.top === next?.top && current?.height === next?.height ? current : next));
    };
    update();
    viewport.addEventListener("resize", update);
    viewport.addEventListener("scroll", update);
    return () => {
      viewport.removeEventListener("resize", update);
      viewport.removeEventListener("scroll", update);
      setArea(null);
    };
  }, [active]);
  return area;
}
