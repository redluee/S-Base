"use client";

import { useCallback, useState } from "react";
import type { PhotoAsset } from "@backend/types/photos";

/** `update` and `remove` for a list that arrived in one piece. */
export function useLocalAssets() {
  const [assets, setAssets] = useState<PhotoAsset[]>([]);
  const remove = useCallback((ids: string[]) => {
    const gone = new Set(ids);
    setAssets((current) => current.filter((asset) => !gone.has(asset.id)));
  }, []);
  const update = useCallback(
    (ids: string[], patch: Partial<PhotoAsset>) => {
      if (patch.deletedAt) return remove(ids);
      const wanted = new Set(ids);
      setAssets((current) => current.map((asset) => (wanted.has(asset.id) ? { ...asset, ...patch, id: asset.id } : asset)));
    },
    [remove],
  );
  return { assets, setAssets, update, remove };
}
