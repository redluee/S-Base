import confetti from "canvas-confetti";
import { useSearchParams } from "next/navigation";
import { useEffect } from "react";

const DURATION_MS = 2500;
const between = (min: number, max: number) => Math.random() * (max - min) + min;

/** Confetti for a workout that was just finished (`?celebrate=true`), once. */
export function useCelebration() {
  const celebrate = useSearchParams()?.get("celebrate") === "true";

  useEffect(() => {
    if (!celebrate) return;
    const end = Date.now() + DURATION_MS;
    const interval = setInterval(() => {
      const left = end - Date.now();
      if (left <= 0) return clearInterval(interval);
      const options = { startVelocity: 30, spread: 360, ticks: 60, zIndex: 50, particleCount: 50 * (left / DURATION_MS), disableForReducedMotion: true };
      confetti({ ...options, origin: { x: between(0.1, 0.3), y: Math.random() - 0.2 } });
      confetti({ ...options, origin: { x: between(0.7, 0.9), y: Math.random() - 0.2 } });
    }, 250);
    window.history.replaceState({ ...window.history.state }, "", window.location.pathname);
    return () => clearInterval(interval);
  }, [celebrate]);
}
