"use client";

import type { PhotoAsset } from "@backend/types/photos";
import { GridWithViewer } from "../shared/grid-with-viewer";
import { SelectionBar, type SelectionTarget } from "../shared/selection-bar";
import { useSelection, type PhotoSelection } from "../shared/use-selection";

export interface BrowserPages {
  assets: PhotoAsset[];
  hasMore?: boolean;
  loadMore?: () => void;
  update: (ids: string[], patch: Partial<PhotoAsset>) => void;
  remove: (ids: string[]) => void;
  reload?: () => void;
}

/** Grid, viewer and selection bar over one list of photos. */
export function AssetBrowser({ pages, actions, selection: outer }: { pages: BrowserPages; actions?: SelectionTarget; selection?: PhotoSelection }) {
  const own = useSelection();
  const selection = outer ?? own;
  const { assets, hasMore, loadMore, update, remove, reload } = pages;
  return (
    <>
      <GridWithViewer assets={assets} update={update} selection={selection} hasMore={hasMore} loadMore={loadMore} />
      <SelectionBar selection={selection} actions={{ update, remove, reload, ...actions }} />
    </>
  );
}
