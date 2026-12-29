"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { PhotoAsset, PhotoChapter, PhotoTimeline } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { onPhotosChanged } from "../shared/photos-bus";
import { usePendingRefresh, useReloadOnRefresh } from "../shared/use-photo-pages";

function patchPreviews(chapters: PhotoChapter[], change: (preview: PhotoAsset[]) => PhotoAsset[]): PhotoChapter[] {
  return chapters.map((chapter) => ({ ...chapter, preview: change(chapter.preview) }));
}

export function useTimeline(initial: PhotoTimeline | null) {
  const [timeline, setTimeline] = useState<PhotoTimeline | null>(initial);
  const [error, setError] = useState<string | null>(null);
  const latest = useRef(timeline);
  const busy = useRef(false);
  const generation = useRef(0);

  useEffect(() => {
    latest.current = timeline;
  });

  const fail = (reason: unknown) => setError(apiErrorMessage(reason, "photos.loadFailed"));

  const reload = useCallback(async () => {
    const run = ++generation.current;
    const wanted = latest.current?.chapters.length ?? 0;
    try {
      let page = await photosApi.timeline();
      const chapters = [...page.chapters];
      while (page.next && chapters.length < wanted) {
        page = await photosApi.timeline(page.next);
        chapters.push(...page.chapters);
      }
      if (run !== generation.current) return;
      setTimeline({ chapters, next: page.next });
      setError(null);
    } catch (reason) {
      if (run === generation.current) fail(reason);
    }
  }, []);

  const loadMore = useCallback(async () => {
    const cursor = latest.current?.next;
    if (!cursor || busy.current) return;
    busy.current = true;
    const run = generation.current;
    try {
      const page = await photosApi.timeline(cursor);
      if (run !== generation.current) return;
      setTimeline((current) => ({ chapters: [...(current?.chapters ?? []), ...page.chapters], next: page.next }));
    } catch (reason) {
      fail(reason);
    } finally {
      busy.current = false;
    }
  }, []);

  useEffect(() => {
    if (!latest.current) void reload();
    return onPhotosChanged(() => void reload());
  }, [reload]);
  useReloadOnRefresh(initial, reload);

  const update = useCallback((ids: string[], patch: Partial<PhotoAsset>) => {
    const wanted = new Set(ids);
    setTimeline(
      (current) =>
        current && {
          ...current,
          chapters: patchPreviews(current.chapters, (preview) =>
            patch.deletedAt
              ? preview.filter((asset) => !wanted.has(asset.id))
              : preview.map((asset) => (wanted.has(asset.id) ? { ...asset, ...patch, id: asset.id } : asset)),
          ),
        },
    );
  }, []);
  const remove = useCallback(() => void reload(), [reload]);

  usePendingRefresh(timeline?.chapters.flatMap((chapter) => chapter.preview) ?? [], update);

  return { timeline, error, reload, loadMore, update, remove };
}
