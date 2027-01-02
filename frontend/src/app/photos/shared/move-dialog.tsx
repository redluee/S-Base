"use client";

import { useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { EventList } from "./event-list";
import { ActionButton } from "./icon-button";
import { SheetDialog } from "./sheet-dialog";
import { showToast } from "./toast";

export function MoveDialog({
  ids,
  onClose,
  onMoved,
}: {
  ids: string[];
  onClose: () => void;
  onMoved: (eventId: string | null) => void;
}) {
  const [title, setTitle] = useState("");
  const [busy, setBusy] = useState(false);

  const run = async (work: () => Promise<string | null>) => {
    setBusy(true);
    try {
      onMoved(await work());
      showToast(t("photos.moved"));
      onClose();
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
      setBusy(false);
    }
  };
  const move = (eventId: string | null) =>
    run(async () => {
      await photosApi.bulk(ids, { action: "moveToEvent", eventId });
      return eventId;
    });

  return (
    <SheetDialog title={t("photos.moveToEvent")} onClose={onClose} form>
      <form
        className="mb-3 flex gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          if (title.trim()) void run(async () => (await photosApi.createEvent(title.trim(), ids)).id);
        }}
      >
        <input
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          aria-label={t("photos.newEventName")}
          placeholder={t("photos.newEventName")}
          className="min-h-11 min-w-0 flex-1 rounded-lg border border-white/20 bg-black px-3 text-base text-white light:placeholder:text-zinc-400"
        />
        <ActionButton type="submit" tone="primary" disabled={busy || !title.trim()}>
          {t("photos.create")}
        </ActionButton>
      </form>
      <ActionButton tone="outline" className="mb-3 w-full" disabled={busy} onClick={() => void move(null)}>
        {t("photos.removeFromEvent")}
      </ActionButton>
      <EventList onPick={(event) => void move(event.id)} />
    </SheetDialog>
  );
}
