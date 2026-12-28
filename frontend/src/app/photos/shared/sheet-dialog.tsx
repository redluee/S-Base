"use client";

import { X } from "lucide-react";
import { type ReactNode, useId } from "react";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";
import { IconButton } from "./icon-button";

export function SheetDialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const titleId = useId();
  return (
    <ModalOverlay
      open
      onClose={onClose}
      label={title}
      labelledBy={titleId}
      className="z-[80]"
      backdropClassName="z-[80]"
      popupClassName="w-full max-w-lg"
    >
      <div className="flex max-h-[85dvh] flex-col gap-3 rounded-2xl bg-popover p-4 ring-1 ring-foreground/10 sm:p-6">
        <div className="flex items-center justify-between gap-3">
          <h2 id={titleId} className="text-xl font-semibold text-white">
            {title}
          </h2>
          <IconButton label={t("photos.close")} onClick={onClose}>
            <X className="size-5" />
          </IconButton>
        </div>
        <div className="min-h-0 overflow-y-auto">{children}</div>
      </div>
    </ModalOverlay>
  );
}
