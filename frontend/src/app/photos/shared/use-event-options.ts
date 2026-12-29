"use client";

import { useEffect, useState } from "react";
import type { PhotoEvent } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";

export function useEventOptions() {
  const [events, setEvents] = useState<PhotoEvent[] | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let alive = true;
    (async () => {
      try {
        const found: PhotoEvent[] = [];
        let cursor: string | null = null;
        do {
          const page: Awaited<ReturnType<typeof photosApi.timeline>> = await photosApi.timeline(cursor);
          for (const chapter of page.chapters) if (chapter.type === "event") found.push(chapter.event);
          cursor = page.next;
          if (alive) setEvents([...found]);
        } while (cursor && alive && found.length < 300);
      } catch (reason) {
        if (alive) setError(apiErrorMessage(reason, "photos.loadFailed"));
      }
    })();
    return () => {
      alive = false;
    };
  }, []);

  return { events, error };
}
