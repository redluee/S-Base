import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";

export function playSectionWave(overlay: HTMLElement | null): void {
  if (!overlay) return;
  if (prefersReducedMotion()) {
    overlay.animate([{ opacity: 0 }, { opacity: 0.14 }, { opacity: 0 }], { duration: 400, easing: "ease-out" });
    return;
  }
  overlay.animate(
    [
      { transform: "scaleX(0)", opacity: 0.22 },
      { transform: "scaleX(1)", opacity: 0.22, offset: 0.55 },
      { transform: "scaleX(1)", opacity: 0 },
    ],
    { duration: 780, easing: "cubic-bezier(0.23, 1, 0.32, 1)" },
  );
}
