"use client";

import { X } from "lucide-react";
import { type ReactNode, useId } from "react";
import { FormOverlay } from "@/components/ui/form-overlay";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";
import { IconButton } from "./icon-button";

interface SheetDialogProps {
  title: string;
  onClose: () => void;
  /** Something can be typed here: ask before a stray press or Escape throws it away. */
  form?: boolean;
  children: ReactNode;
}

export function SheetDialog({ title, onClose, form = false, children }: SheetDialogProps) {
  const Overlay = form ? FormOverlay : ModalOverlay;
  const titleId = useId();
  return (
    <Overlay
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
    </Overlay>
  );
}
