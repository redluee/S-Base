"use client";

import type { DashboardLayout } from "@backend/shared/dashboard";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";
import { createDebouncedSaver, type DebouncedSaver } from "@/components/motion/block-motion";
import { api } from "@/lib/api";
import { useActionError } from "@/lib/use-action-error";

const SAVE_DELAY_MS = 400;

/** The user's own order, sizes and visibility: applied at once, saved to their account shortly after. */
export function useTileLayout(initial: DashboardLayout) {
  const router = useRouter();
  const [layout, setLayout] = useState(initial);
  const [unsaved, setUnsaved] = useState<DashboardLayout | null>(null);
  const [source, setSource] = useState(initial);
  if (source !== initial) {
    setSource(initial);
    if (!unsaved) setLayout(initial);
  }
  const { error, report, clear } = useActionError();
  const saver = useRef<DebouncedSaver<DashboardLayout> | null>(null);

  useEffect(() => {
    let queue = Promise.resolve();
    const current = createDebouncedSaver<DashboardLayout>((next) => {
      queue = queue.then(async () => {
        try {
          await api.dashboard.saveLayout(next);
          clear();
          setUnsaved((latest) => (latest === next ? null : latest));
          router.refresh();
        } catch (err) {
          report(err, "dashboard.layout.failed");
        }
      });
    }, SAVE_DELAY_MS);
    saver.current = current;
    window.addEventListener("pagehide", current.flush);
    return () => {
      window.removeEventListener("pagehide", current.flush);
      current.flush();
    };
  }, [clear, report, router]);

  const change = useCallback((next: DashboardLayout) => {
    setLayout(next);
    setUnsaved(next);
    saver.current?.schedule(next);
  }, []);

  return { layout, change, error };
}
