"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { PhotoAsset, PhotoPage } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { onPhotosChanged } from "./photos-bus";

export interface PhotoPages {
  assets: PhotoAsset[];
  hasMore: boolean;
  loadMore: () => void;
  loading: boolean;
  error: string | null;
  total: number;
  update: (ids: string[], patch: Partial<PhotoAsset>) => void;
  remove: (ids: string[]) => void;
  reload: () => void;
}

interface State {
  assets: PhotoAsset[];
  next: string | null;
  total: number;
  loaded: boolean;
}

const fromPage = (page?: PhotoPage): State =>
  page
    ? { assets: page.assets, next: page.next, total: page.total, loaded: true }
    : { assets: [], next: null, total: 0, loaded: false };

/** `load` is read through a ref, so give the component a `key` when the query changes. */
export function usePhotoPages(load: (cursor: string | null) => Promise<PhotoPage>, initial?: PhotoPage): PhotoPages {
  const [state, setState] = useState<State>(() => fromPage(initial));
  const [loading, setLoading] = useState(!initial);
  const [error, setError] = useState<string | null>(null);
  const loader = useRef(load);
  const latest = useRef(state);
  const busy = useRef(false);
  const generation = useRef(0);

  useEffect(() => {
    loader.current = load;
    latest.current = state;
  });

  const fail = (reason: unknown) => setError(apiErrorMessage(reason, "photos.loadFailed"));

  const reload = useCallback(async () => {
    const run = ++generation.current;
    const wanted = latest.current.assets.length;
    busy.current = true;
    try {
      let page = await loader.current(null);
      const assets = [...page.assets];
      while (page.next && assets.length < wanted) {
        page = await loader.current(page.next);
        assets.push(...page.assets);
      }
      if (run !== generation.current) return;
      setState({ assets, next: page.next, total: page.total, loaded: true });
      setError(null);
    } catch (reason) {
      if (run === generation.current) fail(reason);
    } finally {
      if (run === generation.current) {
        busy.current = false;
        setLoading(false);
      }
    }
  }, []);

  const loadMore = useCallback(async () => {
    const cursor = latest.current.next;
    if (busy.current || !cursor) return;
    busy.current = true;
    const run = generation.current;
    setLoading(true);
    try {
      const page = await loader.current(cursor);
      if (run !== generation.current) return;
      setState((current) => {
        const known = new Set(current.assets.map((asset) => asset.id));
        const fresh = page.assets.filter((asset) => !known.has(asset.id));
        return { assets: [...current.assets, ...fresh], next: page.next, total: page.total, loaded: true };
      });
      setError(null);
    } catch (reason) {
      if (run === generation.current) fail(reason);
    } finally {
      if (run === generation.current) {
        busy.current = false;
        setLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    if (!latest.current.loaded) void reload();
    return onPhotosChanged(() => void reload());
  }, [reload]);
  useReloadOnRefresh(initial, reload);

  const remove = useCallback((ids: string[]) => {
    const gone = new Set(ids);
    setState((current) => {
      const assets = current.assets.filter((asset) => !gone.has(asset.id));
      return { ...current, assets, total: current.total - (current.assets.length - assets.length) };
    });
  }, []);

  const update = useCallback(
    (ids: string[], patch: Partial<PhotoAsset>) => {
      if (patch.deletedAt) return remove(ids);
      const wanted = new Set(ids);
      setState((current) => ({
        ...current,
        assets: current.assets.map((asset) => (wanted.has(asset.id) ? { ...asset, ...patch, id: asset.id } : asset)),
      }));
    },
    [remove],
  );

  usePendingRefresh(state.assets, update);

  return {
    assets: state.assets,
    hasMore: state.next !== null,
    loadMore,
    loading,
    error,
    total: state.total,
    update,
    remove,
    reload,
  };
}

/** Loads again when the page itself was refreshed, for example after going back. Keeps as much in view as before. */
export function useReloadOnRefresh(initial: unknown, reload: () => Promise<void>) {
  const seen = useRef(initial);
  useEffect(() => {
    if (Object.is(seen.current, initial)) return;
    seen.current = initial;
    void reload();
  }, [initial, reload]);
}

export function usePendingRefresh(assets: PhotoAsset[], update: (ids: string[], patch: Partial<PhotoAsset>) => void) {
  const pending = assets
    .filter((asset) => asset.status === "pending")
    .slice(0, 12)
    .map((asset) => asset.id)
    .join(",");
  const [round, setRound] = useState(0);

  useEffect(() => {
    if (!pending) return;
    const timer = setTimeout(async () => {
      await Promise.all(
        pending.split(",").map(async (id) => {
          const detail = await photosApi.asset(id).catch(() => null);
          if (detail && detail.status !== "pending") update([id], detail);
        }),
      );
      setRound((value) => value + 1);
    }, 4000);
    return () => clearTimeout(timer);
  }, [pending, round, update]);
}
