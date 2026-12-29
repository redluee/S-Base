"use client";

import * as React from "react";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";

/** Asks before the text typed in a form window is thrown away. */
function useDiscardConfirm() {
  const { confirm, dialog } = useConfirm();
  const confirmDiscard = () =>
    confirm(t("common.discardTitle"), {
      description: t("common.discardHint"),
      confirmLabel: t("common.discardConfirm"),
      cancelLabel: t("common.discardCancel"),
    });
  return { confirmDiscard, dialog };
}

/**
 * A `ModalOverlay` for a form: Escape or a press next to the window asks first when something was typed.
 * The form's own close and cancel buttons call `onClose` directly and never ask.
 */
function FormOverlay({ onClose, children, ...props }: React.ComponentProps<typeof ModalOverlay>) {
  const typed = React.useRef(false);
  const { confirmDiscard, dialog } = useDiscardConfirm();

  React.useEffect(() => {
    typed.current = false;
  }, [props.open]);

  async function handleDismiss() {
    if (typed.current && !(await confirmDiscard())) return;
    onClose();
  }

  return (
    <ModalOverlay {...props} onClose={() => void handleDismiss()}>
      <div className="contents" onInput={() => (typed.current = true)}>
        {children}
      </div>
      {dialog}
    </ModalOverlay>
  );
}

export { FormOverlay, useDiscardConfirm };
