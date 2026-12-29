"use client";

import { Menu } from "@base-ui/react/menu";
import type { FullWorkoutSession } from "@backend/types/shared";
import { Check, CopyPlus, MoreVertical, Pencil, Trash2, Upload } from "lucide-react";
import Link from "next/link";
import { cleanSessionForExport } from "@/app/workouts/(main)/history/session-export";
import { isQuickStartSession } from "@/app/workouts/templates/session-to-template";
import { useCopy } from "@/components/motion/use-copy";
import { ButtonLink } from "@/components/ui/button-link";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

const ITEM =
  "flex min-h-11 w-full cursor-pointer items-center gap-2.5 px-4 text-left text-sm text-foreground outline-none data-[highlighted]:bg-white/10";

export function HistoryActions({ session, onDelete }: { session: FullWorkoutSession; onDelete: () => void }) {
  const { state, copy } = useCopy();
  const canSaveAsTemplate = isQuickStartSession(session) && (session.exercises?.length ?? 0) > 0;

  return (
    <div className="-mr-2.5 flex shrink-0 items-center gap-1">
      <span role="status" className={cn("text-sm", state === "failed" ? "text-destructive" : "text-muted-foreground")}>
        {state === "copied" && (
          <span className="flex items-center gap-1.5">
            <Check className="size-4 text-brand" aria-hidden="true" />
            {t("Copied!")}
          </span>
        )}
        {state === "failed" && t("Copy failed. Try again.")}
      </span>
      <ButtonLink
        href={`/workouts/session/${session.sessionId}`}
        variant="outline"
        className="min-h-11 rounded-full px-4"
      >
        <Pencil className="mr-1.5 size-4" aria-hidden="true" />
        {t("Edit")}
      </ButtonLink>
      <Menu.Root>
        <Menu.Trigger
          aria-label={t("More options")}
          className="inline-flex size-11 cursor-pointer items-center justify-center rounded-full text-muted-foreground outline-none transition-colors hover:bg-white/[0.06] hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50 data-[popup-open]:bg-white/10"
        >
          <MoreVertical className="size-5" aria-hidden="true" />
        </Menu.Trigger>
        <Menu.Portal>
          <Menu.Positioner align="end" sideOffset={4} className="z-50">
            <Menu.Popup className="w-60 max-w-[calc(100vw-2rem)] rounded-2xl bg-popover py-1.5 ring-1 ring-foreground/10 outline-none">
              {canSaveAsTemplate && (
                <Menu.Item className={ITEM} render={<Link href={`/workouts/new?vanSessie=${session.sessionId}`} />}>
                  <CopyPlus className="size-4 text-muted-foreground" aria-hidden="true" />
                  {t("Save as template")}
                </Menu.Item>
              )}
              <Menu.Item className={ITEM} onClick={() => void copy(JSON.stringify(cleanSessionForExport(session), null, 2))}>
                <Upload className="size-4 text-muted-foreground" aria-hidden="true" />
                {t("Export JSON")}
              </Menu.Item>
              <Menu.Item className={cn(ITEM, "text-destructive")} onClick={onDelete}>
                <Trash2 className="size-4" aria-hidden="true" />
                {t("Delete")}
              </Menu.Item>
            </Menu.Popup>
          </Menu.Positioner>
        </Menu.Portal>
      </Menu.Root>
    </div>
  );
}
