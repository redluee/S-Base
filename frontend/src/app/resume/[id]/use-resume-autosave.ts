"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import type { Resume, ResumeItemInput } from "@backend/types/shared";
import { api, apiErrorMessage } from "@/lib/api";
import { createDebouncedSaver, type DebouncedSaver } from "@/components/motion/block-motion";

const SAVE_DELAY_MS = 600;

export interface ResumeDraft {
  settings: Partial<Resume>;
  items: ResumeItemInput[];
}

/**
 * Saves the latest draft shortly after a change, one save at a time, and at once when the page is left. The page
 * that comes next may have been read before that last save, so it is refreshed after it.
 */
export function useResumeAutosave(resumeId: number) {
  const router = useRouter();
  const [status, setStatus] = useState<"idle" | "saving" | "saved" | "error">("idle");
  const [error, setError] = useState("");
  const saver = useRef<DebouncedSaver<ResumeDraft> | null>(null);

  useEffect(() => {
    let queue = Promise.resolve();
    let latest: ResumeDraft | null = null;
    let saving = 0;
    const current = createDebouncedSaver<ResumeDraft>((draft) => {
      latest = draft;
      saving += 1;
      queue = queue.then(async () => {
        try {
          if (draft !== latest) return;
          await Promise.all([
            api.resume.resumes.update(resumeId, draft.settings),
            api.resume.resumes.setItems(resumeId, draft.items),
          ]);
          if (draft !== latest || current.pending()) return;
          setStatus("saved");
          setError("");
        } catch (err) {
          setStatus("error");
          setError(apiErrorMessage(err, "Er ging iets mis"));
        } finally {
          saving -= 1;
        }
      });
    }, SAVE_DELAY_MS);
    saver.current = current;
    const onHide = () => {
      if (document.visibilityState === "hidden") current.flush();
    };
    document.addEventListener("visibilitychange", onHide);
    window.addEventListener("pagehide", current.flush);
    return () => {
      document.removeEventListener("visibilitychange", onHide);
      window.removeEventListener("pagehide", current.flush);
      current.flush();
      if (saving > 0) void queue.then(() => router.refresh());
    };
  }, [resumeId, router]);

  const schedule = useCallback((draft: ResumeDraft) => {
    setStatus("saving");
    saver.current?.schedule(draft);
  }, []);
  const fail = useCallback((message: string) => {
    setStatus("error");
    setError(message);
  }, []);

  return { status, error, schedule, fail };
}
