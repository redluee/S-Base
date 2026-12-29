"use client";

import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import type { PhotoVariant } from "@backend/shared/photos";
import type { PhotoAsset } from "@backend/types/photos";
import { photoFileUrl } from "@/lib/api/photos";
import { GridTile } from "./grid-tile";
import { chunkRows, justify, type Row, targetRowHeight } from "./justify";
import { useNear, useReachEnd } from "./use-near";
import type { PhotoSelection } from "./use-selection";

export interface PhotoGridProps {
  assets: PhotoAsset[];
  onOpen: (id: string) => void;
  selection?: PhotoSelection;
  onToggleFavorite?: (id: string) => void;
  hasMore?: boolean;
  onLoadMore?: () => void;
  fileUrl?: (id: string, variant: PhotoVariant) => string;
  /** Order used for shift-click ranges when several grids share one selection. */
  order?: string[];
}

const CHUNK_ROWS = 6;

function useWidth() {
  const ref = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(0);
  useLayoutEffect(() => {
    const node = ref.current;
    if (!node) return;
    setWidth(node.clientWidth);
    const observer = new ResizeObserver(() => setWidth(node.clientWidth));
    observer.observe(node);
    return () => observer.disconnect();
  }, []);
  return [ref, width] as const;
}

export function PhotoGrid(props: PhotoGridProps) {
  const { assets, selection, hasMore, onLoadMore, fileUrl = photoFileUrl } = props;
  const [ref, width] = useWidth();
  const chunks = useMemo(
    () => chunkRows(justify(assets, width, targetRowHeight(width)), CHUNK_ROWS),
    [assets, width],
  );
  const sentinel = useReachEnd(Boolean(hasMore && onLoadMore), () => onLoadMore?.(), assets.length);

  const latest = useRef(props);
  useEffect(() => {
    latest.current = props;
  });
  const onSelect = useCallback((id: string, shift: boolean) => {
    const { selection: active, order, assets: list } = latest.current;
    active?.toggle(id, { range: shift, order: order ?? list.map((asset) => asset.id) });
  }, []);
  const onActivate = useCallback(
    (id: string, shift: boolean) => {
      const { selection: active, onOpen } = latest.current;
      if (active && (active.active || shift)) onSelect(id, shift);
      else onOpen(id);
    },
    [onSelect],
  );
  const onFavorite = useCallback((id: string) => latest.current.onToggleFavorite?.(id), []);

  return (
    <div ref={ref} className="flex w-full min-w-0 flex-col gap-1">
      {chunks.map((chunk, index) => (
        <Chunk key={chunk.key} height={chunk.height} rows={chunk.rows} eager={index === 0}>
          {(asset, tileWidth, height) => (
            <GridTile
              key={asset.id}
              asset={asset}
              width={tileWidth}
              height={height}
              src={fileUrl(asset.id, "thumb")}
              selected={selection?.has(asset.id) ?? false}
              selecting={selection?.active ?? false}
              selectable={Boolean(selection)}
              onActivate={onActivate}
              onSelect={onSelect}
              onToggleFavorite={props.onToggleFavorite ? onFavorite : undefined}
            />
          )}
        </Chunk>
      ))}
      {hasMore && <div ref={sentinel} aria-hidden="true" className="h-1" />}
    </div>
  );
}

function Chunk({
  height,
  rows,
  eager,
  children,
}: {
  height: number;
  rows: Row<PhotoAsset>[];
  eager: boolean;
  children: (asset: PhotoAsset, width: number, height: number) => React.ReactNode;
}) {
  const [ref, near] = useNear();
  return (
    <div ref={ref} className="flex flex-col gap-1" style={{ height }}>
      {(near || eager) &&
        rows.map((row) => (
          <div key={row.key} className="flex gap-1" style={{ height: row.height }}>
            {row.tiles.map((tile) => children(tile.item, tile.width, row.height))}
          </div>
        ))}
    </div>
  );
}
