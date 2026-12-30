"use client"

import * as React from "react"
import { Dialog as DialogPrimitive } from "@base-ui/react/dialog"

import { WindowActionError } from "@/components/ui/action-error"
import { cn } from "@/lib/utils"

interface ModalOverlayProps {
  open: boolean
  onClose: () => void
  label: string
  labelledBy?: string
  children: React.ReactNode
  className?: string
  backdropClassName?: string
  popupClassName?: string
  /** Where the focus starts; without it on the first thing that can hold it. */
  initialFocus?: React.ComponentProps<typeof DialogPrimitive.Popup>["initialFocus"]
  /** The content has a place for the message of a failed action: a `WindowActionError` with `inFlow`. */
  placesActionError?: boolean
  /** Stays dark on a page with the light theme of the minor module. */
  dark?: boolean
}

/**
 * Generic full-screen modal overlay with correct dialog semantics
 * (role="dialog", aria-modal, focus trap, Escape-to-close, focus-restore)
 * built on top of @base-ui/react/dialog. Visual styling (backdrop/box) is
 * passed in via className so existing call sites keep their look.
 */
function ModalOverlay({
  open,
  onClose,
  label,
  labelledBy,
  children,
  className,
  backdropClassName,
  popupClassName,
  initialFocus,
  placesActionError,
  dark,
}: ModalOverlayProps) {
  const theme = dark ? "dark" : undefined
  return (
    <DialogPrimitive.Root
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose()
      }}
    >
      <DialogPrimitive.Portal>
        <DialogPrimitive.Backdrop
          data-minor-theme={theme}
          className={cn(
            "stick-bottom fixed inset-0 z-50 bg-background/80 backdrop-blur-sm animate-in fade-in duration-200",
            backdropClassName,
          )}
        />
        {/* Plain centering wrapper (not part of the outside-press hit test) so
            base-ui's Popup bounding box matches the visible content box, and
            clicking the empty padding/backdrop area still dismisses the dialog. */}
        <div
          data-minor-theme={theme}
          className={cn(
            "stick-bottom fixed inset-0 z-50 flex items-center justify-center p-4 pointer-events-none",
            className,
          )}
        >
          <DialogPrimitive.Popup
            initialFocus={initialFocus}
            aria-label={labelledBy ? undefined : label}
            aria-labelledby={labelledBy}
            className={cn("pointer-events-auto min-w-0 outline-none", popupClassName)}
          >
            {children}
            {!placesActionError && <WindowActionError open={open} />}
          </DialogPrimitive.Popup>
        </div>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  )
}

export { ModalOverlay }
