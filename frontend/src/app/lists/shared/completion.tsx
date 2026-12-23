"use client";

import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from "react";
import { DUST_MS } from "@/components/motion/choreography";
import { DustLayer, type DustBurstData } from "@/components/motion/dust";
import { dustParticles, type DustRect } from "@/components/motion/dust-particles";

interface CompletionApi {
  burst: (rect: DustRect, color: string) => void;
}

const CompletionContext = createContext<CompletionApi>({ burst: () => {} });

export function useBurst(): CompletionApi["burst"] {
  return useContext(CompletionContext).burst;
}

let openedAt = 0;

export function markListOpened(): void {
  openedAt = typeof performance === "undefined" ? 0 : performance.now();
}

export function listSettled(settleMs = 700): boolean {
  return typeof performance !== "undefined" && openedAt > 0 && performance.now() - openedAt > settleMs;
}

export function CompletionProvider({ children }: { children: ReactNode }) {
  const [bursts, setBursts] = useState<DustBurstData[]>([]);
  const next = useRef(0);

  const burst = useCallback((rect: DustRect, color: string) => {
    next.current += 1;
    const entry = { id: next.current, color, particles: dustParticles(rect, DUST_MS) };
    setBursts((current) => [...current, entry]);
  }, []);
  const drop = useCallback((id: number) => setBursts((current) => current.filter((b) => b.id !== id)), []);
  const api = useMemo(() => ({ burst }), [burst]);

  return (
    <CompletionContext.Provider value={api}>
      {children}
      <DustLayer bursts={bursts} onDone={drop} />
    </CompletionContext.Provider>
  );
}
