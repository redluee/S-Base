"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { Resume, ResumeItemInput } from "@backend/types/shared";
import { api, apiErrorMessage } from "@/lib/api";
import { createDebouncedSaver, type DebouncedSaver } from "@/components/motion/block-motion";

const SAVE_DELAY_MS = 600;

export interface ResumeDraft {
  settings: Partial<Resume>;
  items: ResumeItemInput[];
}

/** Saves the latest draft shortly after a change, one save at a time, and at once when the page is left. */
export function useResumeAutosave(resumeId: number) {
  const [status, setStatus] = useState<"idle" | "saving" | "saved" | "error">("idle");
  const [error, setError] = useState("");
  const saver = useRef<DebouncedSaver<ResumeDraft> | null>(null);

  useEffect(() => {
    let queue = Promise.resolve();
    let latest: ResumeDraft | null = null;
    const current = createDebouncedSaver<ResumeDraft>((draft) => {
      latest = draft;
      queue = queue.then(async () => {
        if (draft !== latest) return;
        try {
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
    };
  }, [resumeId]);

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
