"use client";

import type { PhotoPage } from "@backend/types/photos";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { GridWithViewer } from "../shared/grid-with-viewer";
import { SelectionBar } from "../shared/selection-bar";
import { EmptyState, LoadError, Loading, PageTitle } from "../shared/states";
import { usePhotoPages } from "../shared/use-photo-pages";
import { useSelection } from "../shared/use-selection";

export function FavoritesClient({ initial }: { initial?: PhotoPage }) {
  const pages = usePhotoPages((cursor) => photosApi.assets({ cursor, favorite: true, limit: 200 }), initial);
  const selection = useSelection();
  return (
    <>
      <PageTitle>{t("photos.favorites")}</PageTitle>
      {pages.error && <LoadError message={pages.error} onRetry={pages.reload} />}
      {pages.loading && pages.assets.length === 0 && <Loading />}
      {!pages.loading && !pages.error && pages.assets.length === 0 && (
        <EmptyState title={t("photos.noFavoritesTitle")}>{t("photos.noFavoritesText")}</EmptyState>
      )}
      <GridWithViewer
        assets={pages.assets}
        update={pages.update}
        selection={selection}
        hasMore={pages.hasMore}
        loadMore={pages.loadMore}
      />
      <SelectionBar selection={selection} actions={pages} />
    </>
  );
}
