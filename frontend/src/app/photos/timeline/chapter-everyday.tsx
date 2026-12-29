"use client";

import { useState } from "react";
import type { PhotoAsset } from "@backend/types/photos";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { formatRange } from "../shared/format";
import { GridWithViewer } from "../shared/grid-with-viewer";
import { ActionButton } from "../shared/icon-button";
import { LoadError, Loading } from "../shared/states";
import { usePhotoPages } from "../shared/use-photo-pages";
import type { PhotoSelection } from "../shared/use-selection";
import { countLabel } from "./chapter-event";
import { ChapterShell } from "./chapter-shell";

export function ChapterEveryday({
  startAt,
  endAt,
  count,
  preview,
  selection,
  update,
}: {
  startAt: string;
  endAt: string;
  count: number;
  preview: PhotoAsset[];
  selection: PhotoSelection;
  update: (ids: string[], patch: Partial<PhotoAsset>) => void;
}) {
  const [expanded, setExpanded] = useState(false);
  return (
    <ChapterShell date={formatRange(startAt, endAt)} note={`${t("photos.everyday")}, ${countLabel(count)}`}>
      {expanded ? (
        <Expanded startAt={startAt} endAt={endAt} selection={selection} />
      ) : (
        <>
          <GridWithViewer assets={preview} update={update} selection={selection} />
          {count > preview.length && (
            <ActionButton tone="outline" className="mt-2.5" onClick={() => setExpanded(true)}>
              {t("photos.showAll", { count: String(count) })}
            </ActionButton>
          )}
        </>
      )}
    </ChapterShell>
  );
}

function Expanded({ startAt, endAt, selection }: { startAt: string; endAt: string; selection: PhotoSelection }) {
  const bounds = startAt <= endAt ? [startAt, endAt] : [endAt, startAt];
  const pages = usePhotoPages((cursor) =>
    photosApi.assets({ cursor, everydayStart: bounds[0], everydayEnd: bounds[1], limit: 200 }),
  );
  if (pages.error) return <LoadError message={pages.error} onRetry={pages.reload} />;
  if (pages.loading && pages.assets.length === 0) return <Loading />;
  return (
    <GridWithViewer
      assets={pages.assets}
      update={pages.update}
      selection={selection}
      hasMore={pages.hasMore}
      loadMore={pages.loadMore}
    />
  );
}
