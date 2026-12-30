"use client";

import { Download, FolderInput, MapPin, Star, Trash2, X } from "lucide-react";
import { type ReactNode, useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { photoFileUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { PlacePicker } from "../map/place-picker";
import { bulkAll, downloadOriginals } from "./bulk-api";
import { IconButton } from "./icon-button";
import { MoveDialog } from "./move-dialog";
import { notifyPhotosChanged } from "./photos-bus";
import { showToast } from "./toast";
import { trashWithUndo } from "./trash-action";
import type { PhotoPages } from "./use-photo-pages";
import type { PhotoSelection } from "./use-selection";

export interface SelectionAction {
  key: string;
  label: string;
  icon: ReactNode;
  onRun: (ids: string[]) => void;
}

/** Pass the `usePhotoPages` result (or a subset) so the default actions can update what is on screen. */
export type SelectionTarget = Partial<Pick<PhotoPages, "update" | "remove" | "reload">> & {
  extra?: SelectionAction[];
  /** Replace the default actions with only `extra`. */
  only?: boolean;
};

export function SelectionBar({ selection, actions = {} }: { selection: PhotoSelection; actions?: SelectionTarget }) {
  const [dialog, setDialog] = useState<"move" | "place" | null>(null);
  if (!selection.active) return null;
  const ids = [...selection.ids];
  const refresh = () => (actions.reload ? actions.reload() : notifyPhotosChanged());

  const run = async (work: () => Promise<void>) => {
    try {
      await work();
      selection.clear();
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };

  const defaults: SelectionAction[] = [
    {
      key: "favorite",
      label: t("photos.favorite"),
      icon: <Star className="size-5" />,
      onRun: (chosen) =>
        void run(async () => {
          await bulkAll(chosen, { action: "favorite" });
          actions.update?.(chosen, { favorite: true });
          showToast(t("photos.favorited"));
        }),
    },
    { key: "move", label: t("photos.moveToEvent"), icon: <FolderInput className="size-5" />, onRun: () => setDialog("move") },
    { key: "place", label: t("photos.setPlace"), icon: <MapPin className="size-5" />, onRun: () => setDialog("place") },
    {
      key: "download",
      label: t("photos.download"),
      icon: <Download className="size-5" />,
      onRun: (chosen) => downloadOriginals(chosen.map((id) => photoFileUrl(id, "original", true))),
    },
    {
      key: "trash",
      label: t("photos.toTrash"),
      icon: <Trash2 className="size-5" />,
      onRun: (chosen) =>
        void run(async () => {
          if (await trashWithUndo(chosen)) actions.remove?.(chosen);
        }),
    },
  ];
  const list = [...(actions.only ? [] : defaults), ...(actions.extra ?? [])];

  return (
    <>
      <div
        role="toolbar"
        aria-label={t("photos.selectionActions")}
        className="stick-bottom fixed inset-x-2 bottom-[calc(0.5rem+env(safe-area-inset-bottom))] z-40 mx-auto flex max-w-fit flex-wrap items-center justify-center gap-1 rounded-2xl bg-popover p-1 ring-1 ring-white/15"
      >
        <IconButton label={t("photos.clearSelection")} onClick={selection.clear}>
          <X className="size-5" />
        </IconButton>
        <span aria-live="polite" className="pr-2 text-sm font-medium whitespace-nowrap text-white">
          {t("photos.selectedCount", { count: String(selection.count) })}
        </span>
        {list.map((action) => (
          <IconButton key={action.key} label={action.label} onClick={() => action.onRun(ids)}>
            {action.icon}
          </IconButton>
        ))}
      </div>
      {dialog === "move" && (
        <MoveDialog
          ids={ids}
          onClose={() => setDialog(null)}
          onMoved={() => {
            selection.clear();
            refresh();
          }}
        />
      )}
      {dialog === "place" && (
        <PlacePicker
          onClose={() => setDialog(null)}
          onPick={(placeId) => {
            setDialog(null);
            void run(async () => {
              await bulkAll(ids, { action: "setPlace", placeId });
              refresh();
              showToast(t("photos.placeSaved"));
            });
          }}
        />
      )}
    </>
  );
}
