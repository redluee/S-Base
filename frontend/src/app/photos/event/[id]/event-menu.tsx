"use client";

import { Merge, MoreHorizontal, Scissors, Trash2 } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import type { PhotoEvent } from "@backend/types/photos";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { EventList } from "../../shared/event-list";
import { formatShortDay } from "../../shared/format";
import { ActionButton } from "../../shared/icon-button";
import { notifyPhotosChanged } from "../../shared/photos-bus";
import { SheetDialog } from "../../shared/sheet-dialog";
import { eventTitle } from "../../shared/titles";
import { showToast } from "../../shared/toast";
import type { EventDay } from "./event-days";

export function useSplit(eventId: string) {
  const router = useRouter();
  return async (at: string) => {
    try {
      const parts = await photosApi.splitEvent(eventId, at);
      showToast(t("photos.eventSplit"));
      notifyPhotosChanged();
      const other = parts.find((part) => part.id !== eventId);
      if (other) router.push(`/photos/event/${other.id}`);
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };
}

type Panel = "menu" | "merge" | "split";

export function EventMenu({ event, days }: { event: PhotoEvent; days: EventDay[] }) {
  const router = useRouter();
  const split = useSplit(event.id);
  const { confirm, dialog } = useConfirm();
  const [panel, setPanel] = useState<Panel | null>(null);

  const act = async (work: () => Promise<unknown>, message: string, after: () => void) => {
    try {
      await work();
      showToast(message);
      after();
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };
  const remove = async () => {
    setPanel(null);
    if (!(await confirm(t("photos.deleteEventTitle"), { description: t("photos.deleteEventText") }))) return;
    await act(() => photosApi.removeEvent(event.id), t("photos.eventDeleted"), () => router.push("/photos"));
  };
  const merge = (other: PhotoEvent) => {
    setPanel(null);
    void act(() => photosApi.mergeEvents(event.id, other.id), t("photos.eventMerged"), () => {
      notifyPhotosChanged();
      router.refresh();
    });
  };

  return (
    <>
      <ActionButton aria-label={t("photos.more")} onClick={() => setPanel("menu")}>
        <MoreHorizontal />
      </ActionButton>
      {panel === "menu" && (
        <SheetDialog title={eventTitle(event)} onClose={() => setPanel(null)}>
          <div className="flex flex-col gap-2">
            <ActionButton onClick={() => setPanel("merge")}>
              <Merge />
              {t("photos.mergeEvent")}
            </ActionButton>
            <ActionButton onClick={() => setPanel("split")} disabled={days.length < 2}>
              <Scissors />
              {t("photos.splitEvent")}
            </ActionButton>
            <ActionButton tone="danger" onClick={() => void remove()}>
              <Trash2 />
              {t("photos.deleteEvent")}
            </ActionButton>
          </div>
        </SheetDialog>
      )}
      {panel === "merge" && (
        <SheetDialog title={t("photos.mergeEvent")} onClose={() => setPanel(null)}>
          <p className="mb-3 text-sm text-zinc-400">{t("photos.mergeHint")}</p>
          <EventList exclude={event.id} onPick={merge} />
        </SheetDialog>
      )}
      {panel === "split" && (
        <SheetDialog title={t("photos.splitEvent")} onClose={() => setPanel(null)}>
          <p className="mb-3 text-sm text-zinc-400">{t("photos.splitHint")}</p>
          <div className="flex flex-col gap-2">
            {days.slice(1).map((day) => (
              <ActionButton
                key={day.date}
                onClick={() => {
                  setPanel(null);
                  void split(day.assets[0].takenAt);
                }}
              >
                {t("photos.splitFrom", { date: formatShortDay(day.date) })}
              </ActionButton>
            ))}
          </div>
        </SheetDialog>
      )}
      {dialog}
    </>
  );
}
