import { useRef } from "react";
import { typeClock } from "@/app/workouts/duration";

/** A time field shows its whole time selected until something is typed, also after a second click. */
export function useClockField() {
  const justOpened = useRef(false);
  const select = (input: HTMLInputElement) => requestAnimationFrame(() => input.select());

  return {
    open(input: HTMLInputElement) {
      justOpened.current = true;
      select(input);
    },
    click(input: HTMLInputElement) {
      if (justOpened.current) select(input);
    },
    type(raw: string, shown: string): string {
      const replacing = justOpened.current;
      justOpened.current = false;
      return typeClock(raw, shown, replacing);
    },
  };
}
