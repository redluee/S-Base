"use client";

import { Pencil } from "lucide-react";
import { useState } from "react";
import type { PhotoDetail } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { formatShortDay, formatTime } from "../shared/format";
import { ActionButton, IconButton } from "../shared/icon-button";
import { showToast } from "../shared/toast";

export function DetailsDate({ detail, onSaved }: { detail: PhotoDetail; onSaved: (detail: PhotoDetail) => void }) {
  const [value, setValue] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const save = async () => {
    if (!value) return;
    setBusy(true);
    try {
      const takenAt = value.length === 16 ? `${value}:00` : value.slice(0, 19);
      onSaved(await photosApi.updateAsset(detail.id, { takenAt }));
      setValue(null);
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    } finally {
      setBusy(false);
    }
  };

  if (value === null) {
    return (
      <div className="flex items-start justify-between gap-2">
        <div>
          <h2 className="text-lg font-semibold text-white">{formatShortDay(detail.takenAt)}</h2>
          <p className="text-sm text-zinc-400">{t("photos.atTime", { time: formatTime(detail.takenAt) })}</p>
        </div>
        <IconButton label={t("photos.editDate")} onClick={() => setValue(detail.takenAt.slice(0, 19))}>
          <Pencil className="size-4" />
        </IconButton>
      </div>
    );
  }
  return (
    <form
      className="flex flex-col gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        void save();
      }}
    >
      <label className="flex flex-col gap-1.5 text-xs text-zinc-400">
        {t("photos.dateAndTime")}
        <input
          type="datetime-local"
          step={1}
          value={value}
          onChange={(event) => setValue(event.target.value)}
          className="min-h-11 rounded-lg border border-white/20 bg-black px-3 text-base text-white"
        />
      </label>
      <div className="flex gap-2">
        <ActionButton type="submit" tone="primary" disabled={busy || !value}>
          {t("photos.save")}
        </ActionButton>
        <ActionButton tone="outline" onClick={() => setValue(null)}>
          {t("photos.cancel")}
        </ActionButton>
      </div>
    </form>
  );
}
