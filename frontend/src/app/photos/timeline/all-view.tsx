"use client";

import { useState } from "react";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { PhotoViewer } from "../viewer/photo-viewer";
import { toggleFavorite } from "../shared/favorite";
import { formatMonth } from "../shared/format";
import { PhotoGrid } from "../shared/photo-grid";
import { SelectionBar } from "../shared/selection-bar";
import { EmptyState, LoadError, Loading } from "../shared/states";
import { useReachEnd } from "../shared/use-near";
import { usePhotoPages } from "../shared/use-photo-pages";
import { useSelection } from "../shared/use-selection";
import { groupBy } from "./month-groups";

export function AllView({ month }: { month: string | null }) {
  const pages = usePhotoPages((cursor) => photosApi.assets({ cursor, month: month ?? undefined, limit: 200 }));
  const selection = useSelection();
  const [openId, setOpenId] = useState<string | null>(null);
  const sentinel = useReachEnd(pages.hasMore, pages.loadMore, pages.assets.length);
  const months = groupBy(pages.assets, (asset) => asset.takenAt.slice(0, 7));
  const order = pages.assets.map((asset) => asset.id);

  if (pages.assets.length === 0) {
    if (pages.error) return <LoadError message={pages.error} onRetry={pages.reload} />;
    if (pages.loading) return <Loading />;
    return <EmptyState title={t("photos.emptyTitle")}>{t("photos.emptyText")}</EmptyState>;
  }

  return (
    <>
      {months.map((group) => (
        <section key={group.key} className="mb-8">
          <h2 className="mb-3 text-[0.95rem] font-semibold text-white capitalize">{formatMonth(group.key)}</h2>
          <PhotoGrid
            assets={group.items}
            order={order}
            onOpen={setOpenId}
            selection={selection}
            onToggleFavorite={(id) => toggleFavorite(pages.assets, id, pages.update)}
          />
        </section>
      ))}
      {pages.hasMore && <div ref={sentinel} className="h-10">{!pages.error && <Loading />}</div>}
      {pages.error && <LoadError message={pages.error} onRetry={pages.loadMore} />}
      <PhotoViewer
        assets={pages.assets}
        openId={openId}
        onClose={() => setOpenId(null)}
        onNavigate={setOpenId}
        onChange={({ id, ...patch }) => pages.update([id], patch)}
        hasMore={pages.hasMore}
        onLoadMore={pages.loadMore}
      />
      <SelectionBar selection={selection} actions={pages} />
    </>
  );
}
