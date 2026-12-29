"use client";

import { useState } from "react";
import type { PhotoAsset } from "@backend/types/photos";
import { PhotoViewer } from "../viewer/photo-viewer";
import { toggleFavorite } from "./favorite";
import { PhotoGrid } from "./photo-grid";
import type { PhotoSelection } from "./use-selection";

export interface GridWithViewerProps {
  assets: PhotoAsset[];
  update: (ids: string[], patch: Partial<PhotoAsset>) => void;
  selection?: PhotoSelection;
  hasMore?: boolean;
  loadMore?: () => void;
}

export function GridWithViewer({ assets, update, selection, hasMore, loadMore }: GridWithViewerProps) {
  const [openId, setOpenId] = useState<string | null>(null);
  return (
    <>
      <PhotoGrid
        assets={assets}
        onOpen={setOpenId}
        selection={selection}
        onToggleFavorite={(id) => toggleFavorite(assets, id, update)}
        hasMore={hasMore}
        onLoadMore={loadMore}
      />
      <PhotoViewer
        assets={assets}
        openId={openId}
        onClose={() => setOpenId(null)}
        onNavigate={setOpenId}
        onChange={({ id, ...patch }) => update([id], patch)}
        hasMore={hasMore}
        onLoadMore={loadMore}
      />
    </>
  );
}
