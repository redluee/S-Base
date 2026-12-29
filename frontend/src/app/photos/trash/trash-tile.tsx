import Image from "next/image";
import { trashDaysLeft } from "@backend/shared/photos";
import type { PhotoAsset } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { photoFileUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";

export function TrashTile({ asset, onRestore, onPurge }: { asset: PhotoAsset; onRestore: () => void; onPurge: () => void }) {
  const days = trashDaysLeft(asset.deletedAt ?? new Date().toISOString());
  return (
    <li className="flex flex-col gap-2">
      <span className="relative block aspect-[4/3] overflow-hidden rounded-xl bg-secondary">
        <Image src={photoFileUrl(asset.id, "thumb")} alt={asset.name} fill unoptimized className="object-cover" />
      </span>
      <span className="text-sm text-muted-foreground">{t(days === 1 ? "photos.trashPage.dayLeft" : "photos.trashPage.daysLeft", { days: String(days) })}</span>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" className="min-h-11 flex-1 px-3" onClick={onRestore}>
          {t("photos.trashPage.restore")}
        </Button>
        <Button variant="ghost" className="min-h-11 px-3 text-destructive" onClick={onPurge}>
          {t("photos.trashPage.purge")}
        </Button>
      </div>
    </li>
  );
}
