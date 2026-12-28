import { apiErrorMessage } from "@/lib/api/core";
import { t } from "@/lib/lang";
import { bulkAll } from "./bulk-api";
import { notifyPhotosChanged } from "./photos-bus";
import { showToast } from "./toast";

/** Moves photos to the trash and offers undo. Resolves false when the request failed. */
export async function trashWithUndo(ids: string[]): Promise<boolean> {
  try {
    await bulkAll(ids, { action: "trash" });
  } catch (error) {
    showToast(apiErrorMessage(error, "photos.actionFailed"));
    return false;
  }
  showToast(t(ids.length === 1 ? "photos.trashedOne" : "photos.trashedMany", { count: String(ids.length) }), () => {
    bulkAll(ids, { action: "restore" })
      .then(notifyPhotosChanged)
      .catch((error) => showToast(apiErrorMessage(error, "photos.actionFailed")));
  });
  return true;
}
