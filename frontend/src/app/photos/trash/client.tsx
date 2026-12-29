"use client";

import { PHOTO_TRASH_DAYS } from "@backend/shared/photos";
import type { PhotoAsset, PhotoPage } from "@backend/types/photos";
import { ActionErrorScope } from "@/components/ui/action-error";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { usePhotoPages } from "../shared/use-photo-pages";
import { TrashTile } from "./trash-tile";
import { PageTitle } from "../shared/states";

export function TrashClient({ initial }: { initial?: PhotoPage }) {
  const pages = usePhotoPages((cursor) => photosApi.trash(cursor), initial);
  const actionError = useActionError();
  const { report, clear } = actionError;
  const { confirm, dialog } = useConfirm();

  const act = async (asset: PhotoAsset, action: "restore" | "purge") => {
    if (action === "purge" && !(await confirm(t("photos.trashPage.purgeTitle"), { description: t("photos.trashPage.purgeHint"), confirmLabel: t("photos.trashPage.purge") }))) return;
    clear();
    try {
      await photosApi.bulk([asset.id], { action });
      pages.remove([asset.id]);
    } catch (err) {
      report(err, "photos.trashPage.failed");
    }
  };

  const empty = async () => {
    if (!(await confirm(t("photos.trashPage.emptyTitle"), { description: t("photos.trashPage.emptyHint"), confirmLabel: t("photos.trashPage.emptyAll") }))) return;
    clear();
    try {
      await photosApi.emptyTrash();
      pages.reload();
    } catch (err) {
      report(err, "photos.trashPage.failed");
    }
  };

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-4 py-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <PageTitle>{t("photos.trash")}</PageTitle>
        {pages.assets.length > 0 && (
          <Button variant="destructive" className="min-h-11 px-4" onClick={empty}>
            {t("photos.trashPage.emptyAll")}
          </Button>
        )}
      </div>
      <p className="max-w-prose text-sm text-pretty text-muted-foreground">{t("photos.trashPage.intro", { days: String(PHOTO_TRASH_DAYS) })}</p>
      <InlineAlert>{pages.error}</InlineAlert>
      {!pages.loading && pages.assets.length === 0 && !pages.error && <p className="text-sm">{t("photos.trashPage.nothing")}</p>}
      <ul className="grid grid-cols-2 gap-x-3 gap-y-5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
        {pages.assets.map((asset) => (
          <TrashTile key={asset.id} asset={asset} onRestore={() => act(asset, "restore")} onPurge={() => act(asset, "purge")} />
        ))}
      </ul>
      {pages.hasMore && (
        <Button variant="outline" className="min-h-11 self-center px-6" disabled={pages.loading} onClick={pages.loadMore}>
          {t("photos.loadMore")}
        </Button>
      )}
      {dialog}
    </ActionErrorScope>
  );
}
