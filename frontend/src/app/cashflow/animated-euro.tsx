"use client";

import { useSyncExternalStore } from "react";
import { mixNumber, useTween } from "../finance/use-tween";
import { formatEuro } from "./cashflow-format";

const noChanges = () => () => {};
const easeOut = (progress: number) => 1 - (1 - progress) ** 3;

/**
 * An amount that counts up when its page is opened from another one, and that runs on to the new amount when it changes.
 * What comes from the server is right at once: nobody should read a wrong amount while the page loads.
 */
export function AnimatedEuro({ amount }: { amount: number }) {
  const fromServer = useSyncExternalStore(noChanges, () => false, () => true);
  const shown = useTween(amount, fromServer ? amount : 0, mixNumber, easeOut);
  return <>{formatEuro(shown)}</>;
}
