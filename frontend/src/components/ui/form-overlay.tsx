"use client";

import * as React from "react";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";

/** Asks before the text typed in a form is thrown away. The texts are about a window, unless others are given. */
function useDiscardConfirm(texts: { hint?: string; confirm?: string } = {}) {
  const { confirm, dialog } = useConfirm();
  const asking = React.useRef<Promise<boolean> | null>(null);
  const confirmDiscard = () => {
    // The back button can be pressed again while the question is still open.
    asking.current ??= confirm(t("common.discardTitle"), {
      description: t(texts.hint ?? "common.discardHint"),
      confirmLabel: t(texts.confirm ?? "common.discardConfirm"),
      cancelLabel: t("common.discardCancel"),
    }).finally(() => {
      asking.current = null;
    });
    return asking.current;
  };
  return { confirmDiscard, dialog };
}

const FormDismissContext = React.createContext<{ dismiss: () => void }>({ dismiss: () => {} });

/** For what is inside a `FormOverlay`: `dismiss` closes it the way Escape does, so it asks first when something was typed. */
const useFormDismiss = () => React.useContext(FormDismissContext);

/**
 * A `ModalOverlay` for a form: Escape or a press next to the window asks first when something was typed.
 * The form's own close and cancel buttons call `onClose` directly and never ask, unless they use `useFormDismiss`.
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
  const latest = React.useRef(handleDismiss);
  React.useEffect(() => {
    latest.current = handleDismiss;
  });
  const dismissal = React.useMemo(() => ({ dismiss: () => void latest.current() }), []);

  return (
    <ModalOverlay {...props} onClose={() => void handleDismiss()}>
      <div className="contents" onInput={() => (typed.current = true)}>
        <FormDismissContext value={dismissal}>{children}</FormDismissContext>
      </div>
      {dialog}
    </ModalOverlay>
  );
}

export { FormOverlay, useDiscardConfirm, useFormDismiss };
