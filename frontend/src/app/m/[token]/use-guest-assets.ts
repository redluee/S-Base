"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { PhotoAsset, PhotoPage } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";

const POLL_MS = 5000;

export interface GuestPages {
  assets: PhotoAsset[];
  hasMore: boolean;
  loadMore: () => Promise<void>;
  reload: () => Promise<void>;
  error: string | null;
  loaded: boolean;
}

/** Like `usePhotoPages`, but it never calls the owner's API: guests have no session. */
export function useGuestAssets(token: string): GuestPages {
  const [page, setPage] = useState<PhotoPage | null>(null);
  const [error, setError] = useState<string | null>(null);
  const latest = useRef<PhotoPage | null>(null);
  const busy = useRef(false);

  const store = useCallback((next: PhotoPage) => {
    latest.current = next;
    setPage(next);
    setError(null);
  }, []);

  const reload = useCallback(async () => {
    try {
      const wanted = latest.current?.assets.length ?? 0;
      let next = await photosApi.guestAssets(token);
      const assets = [...next.assets];
      while (next.next && assets.length < wanted) {
        next = await photosApi.guestAssets(token, next.next);
        assets.push(...next.assets);
      }
      store({ ...next, assets });
    } catch (err) {
      setError(apiErrorMessage(err, "photos.guest.loadFailed"));
    }
  }, [token, store]);

  const loadMore = useCallback(async () => {
    const current = latest.current;
    if (!current?.next || busy.current) return;
    busy.current = true;
    try {
      const next = await photosApi.guestAssets(token, current.next);
      store({ ...next, assets: [...current.assets, ...next.assets] });
    } catch (err) {
      setError(apiErrorMessage(err, "photos.guest.loadFailed"));
    } finally {
      busy.current = false;
    }
  }, [token, store]);

  useEffect(() => {
    void Promise.resolve().then(reload);
  }, [reload]);

  const pending = page?.assets.some((asset) => asset.status === "pending") ?? false;
  useEffect(() => {
    if (!pending) return;
    const timer = setInterval(reload, POLL_MS);
    return () => clearInterval(timer);
  }, [pending, reload]);

  return { assets: page?.assets ?? [], hasMore: Boolean(page?.next), loadMore, reload, error, loaded: page !== null };
}
