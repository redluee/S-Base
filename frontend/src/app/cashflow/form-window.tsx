"use client";

import { X } from "lucide-react";
import { type FormEvent, type ReactNode, type RefObject, useRef } from "react";
import { WindowActionError } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { FormOverlay, useFormDismiss } from "@/components/ui/form-overlay";
import { InlineAlert } from "@/components/ui/inline-alert";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { PRIMARY_BUTTON, ROUND_BUTTON, SECONDARY_BUTTON } from "./styles";
import { useBackButton } from "./use-back-button";

/** A sheet from the bottom edge, as in finance; in the middle of the screen on a desktop. */
const PLACE = "items-end p-0 lg:items-center lg:p-6";
const PANEL =
  "flex max-h-[calc(100dvh-3rem)] w-full flex-col overflow-hidden rounded-t-fin-sheet bg-fin-sheet text-fin-fg animate-in slide-in-from-bottom-16 duration-450 ease-fin-bounce lg:rounded-fin-sheet lg:zoom-in-95 lg:slide-in-from-bottom-4";
const BODY = "min-h-0 flex-1 overflow-y-auto overscroll-contain px-4 pt-3 pb-6 sm:px-5";
const FOOTER = "flex shrink-0 flex-wrap items-center gap-2 px-4 pt-3 pb-[max(1rem,env(safe-area-inset-bottom))] sm:px-5";
const BACKDROP = "bg-fin-backdrop backdrop-blur-none";
/** With another window on top of it, this one is as dark as the page. */
const POPUP =
  "relative w-full after:pointer-events-none after:absolute after:inset-0 after:rounded-t-fin-sheet lg:after:rounded-fin-sheet data-nested-dialog-open:after:bg-fin-backdrop";

export function WindowTitle({ title, lead, subtitle, onClose, children }: {
  title: string;
  /** An `IconTile` or a `ClientAvatar`. */
  lead?: ReactNode;
  subtitle?: ReactNode;
  onClose: () => void;
  children?: ReactNode;
}) {
  return (
    <div className="shrink-0 px-4 pt-3 pb-2 sm:px-5">
      <div aria-hidden="true" className="mx-auto mb-3 h-1 w-10 rounded-full bg-fin-line lg:hidden" />
      <div className="flex items-start justify-between gap-3">
        {lead}
        <div className={cn("min-w-0 flex-1", lead ? "self-center" : "pt-1.5")}>
          <h2 className="font-fin-display text-fin-amount text-fin-strong wrap-anywhere">{title}</h2>
          {subtitle && <p className="mt-0.5 text-sm font-medium text-fin-muted wrap-anywhere">{subtitle}</p>}
        </div>
        <div className="flex shrink-0 items-center gap-2">
          {children}
          <button type="button" onClick={onClose} aria-label={t("Sluiten")} className={cn(ROUND_BUTTON, "bg-fin-raised hover:bg-fin-line")}>
            <X className="size-4" strokeWidth={2.5} aria-hidden="true" />
          </button>
        </div>
      </div>
    </div>
  );
}

interface FormWindowProps {
  title: string;
  lead?: ReactNode;
  subtitle?: ReactNode;
  onClose: () => void;
  /** Give the fields that are wrong an error; the first of them then gets the focus. */
  onSubmit: () => void;
  submitLabel: string;
  busyLabel?: string;
  busy: boolean;
  submitDisabled?: boolean;
  /** Why saving failed; stays next to the button that was pressed. */
  error?: string | null;
  wide?: boolean;
  children: ReactNode;
}

/** The form itself. Its cross and the back button ask first when something was typed; "Annuleren" says it all. */
function WindowForm({ title, lead, subtitle, onClose, onSubmit, submitLabel, busyLabel, busy, submitDisabled, error, body, children }: Omit<
  FormWindowProps,
  "wide"
> & { body: RefObject<HTMLDivElement | null> }) {
  const { dismiss } = useFormDismiss();
  useBackButton(() => {
    dismiss();
    return true;
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    event.stopPropagation();
    if (busy || submitDisabled) return;
    if (!hasWrongNumber(event.currentTarget)) onSubmit();
    focusFirstInvalid(event.currentTarget);
  }
  return (
    <form onSubmit={submit} noValidate className={PANEL}>
      <WindowTitle title={title} lead={lead} subtitle={subtitle} onClose={dismiss} />
      <div ref={body} className={BODY}>{children}</div>
      <div className={FOOTER}>
        <InlineAlert className="w-full">{error}</InlineAlert>
        <Button type="button" variant="outline" onClick={onClose} className={SECONDARY_BUTTON}>
          {t("Annuleren")}
        </Button>
        <Button type="submit" disabled={busy || submitDisabled} className={cn(PRIMARY_BUTTON, "flex-1")}>
          {busy ? (busyLabel ?? t("Bezig met opslaan...")) : submitLabel}
        </Button>
      </div>
    </form>
  );
}

/** Behind what is filled in already. The window selects all of it, and then one key is enough to lose it. */
const atTheEnd = ({ currentTarget: field }: FocusEvent) =>
  setTimeout(() => field instanceof HTMLInputElement && field.setSelectionRange(field.value.length, field.value.length));

/** A form in a sheet. Its buttons are always in view. */
export function FormWindow({ wide, ...form }: FormWindowProps) {
  const body = useRef<HTMLDivElement>(null);

  /** Ready to type, except where that would put a keyboard over half of the window. */
  function firstField() {
    if (!window.matchMedia("(pointer: fine)").matches) return true;
    const field = body.current?.querySelector<HTMLElement>("input:not([type=file]), select, textarea") ?? null;
    if (field instanceof HTMLInputElement && field.type === "text") field.addEventListener("focus", atTheEnd, { once: true });
    return field ?? true;
  }
  return (
    <FormOverlay
      open
      onClose={form.onClose}
      label={form.title}
      initialFocus={firstField}
      className={PLACE}
      backdropClassName={BACKDROP}
      popupClassName={cn(POPUP, wide ? "max-w-5xl" : "max-w-[560px]")}
    >
      <WindowForm {...form} body={body} />
    </FormOverlay>
  );
}

/** A window to read or to choose in. Give the buttons in `footer`. */
export function InfoWindow({ title, lead, subtitle, onClose, actions, footer, wide, children }: {
  title: string;
  lead?: ReactNode;
  subtitle?: ReactNode;
  onClose: () => void;
  actions?: ReactNode;
  footer?: ReactNode;
  wide?: boolean;
  children: ReactNode;
}) {
  useBackButton(() => {
    onClose();
    return true;
  });
  return (
    <ModalOverlay
      open
      onClose={onClose}
      label={title}
      className={PLACE}
      backdropClassName={BACKDROP}
      popupClassName={cn(POPUP, wide ? "max-w-4xl" : "max-w-[560px]")}
      placesActionError
    >
      <div className={PANEL}>
        <WindowTitle title={title} lead={lead} subtitle={subtitle} onClose={onClose}>
          {actions}
        </WindowTitle>
        <div className={BODY}>{children}</div>
        <WindowActionError inFlow className="mx-4 mt-3 shrink-0 last:mb-[max(1rem,env(safe-area-inset-bottom))] sm:mx-5" />
        {footer && <div className={FOOTER}>{footer}</div>}
      </div>
    </ModalOverlay>
  );
}

/** An `AmountInput` with text that is no number, which would silently be saved as empty, or with a number that can not be right. */
export const hasWrongNumber = (container: ParentNode) => container.querySelector("[data-wrong-number]") !== null;

/** Moves to the first field that was refused, if there is one, so the reason is in view. */
export function focusFirstInvalid(container: ParentNode) {
  requestAnimationFrame(() => {
    const field = container.querySelector<HTMLElement>('[aria-invalid="true"]');
    field?.focus();
    field?.scrollIntoView({ block: "center" });
  });
}
