"use client";

import { useEffect, useId, useRef, useState, type ReactNode, type RefObject } from "react";
import { createPortal } from "react-dom";
import { X } from "lucide-react";
import { t } from "@/lib/lang";
import { RoundButton, cx } from "./ui";

const EXIT_MS = 320;
const focusable = 'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Bottom sheet dialog from the design. Stays mounted for the exit animation, portals to <body>,
 * traps focus, closes on Escape and backdrop click, locks page scroll, restores focus on close.
 * On desktop it is the same bottom sheet, centred and at most 560px wide.
 */
export function Sheet({
  open,
  onClose,
  title,
  caption,
  icon,
  initialFocus,
  focusKey,
  children,
  className = "",
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  caption?: ReactNode;
  /** 28px glyph left of the title. */
  icon?: ReactNode;
  /** Element to focus on open, or a container whose first focusable control gets focus. */
  initialFocus?: RefObject<HTMLElement | null>;
  /** Change it when the content switches step: focus moves into the new content again. */
  focusKey?: string | number;
  children: ReactNode;
  className?: string;
}) {
  const [mounted, setMounted] = useState(open);
  const [entered, setEntered] = useState(false);
  if (open && !mounted) setMounted(true);
  const dialog = useRef<HTMLDivElement>(null);
  const closeRef = useRef(onClose);
  const titleId = useId();
  const captionId = useId();

  useEffect(() => {
    closeRef.current = onClose;
  }, [onClose]);

  useEffect(() => {
    if (open) {
      const frame = requestAnimationFrame(() => requestAnimationFrame(() => setEntered(true)));
      return () => cancelAnimationFrame(frame);
    }
    const timer = setTimeout(() => {
      setEntered(false);
      setMounted(false);
    }, EXIT_MS);
    return () => clearTimeout(timer);
  }, [open]);

  useEffect(() => {
    if (!mounted) return;
    const previous = document.activeElement as HTMLElement | null;
    const { body } = document;
    const overflow = body.style.overflow;
    const padding = body.style.paddingRight;
    const scrollbar = window.innerWidth - document.documentElement.clientWidth;
    body.style.overflow = "hidden";
    if (scrollbar > 0) body.style.paddingRight = `${scrollbar}px`;
    return () => {
      body.style.overflow = overflow;
      body.style.paddingRight = padding;
      previous?.focus?.();
    };
  }, [mounted]);

  useEffect(() => {
    if (!open || !mounted) return;
    const node = dialog.current;
    if (!node) return;
    const root = initialFocus?.current;
    const preferred = root ? (root.matches(focusable) ? root : root.querySelector<HTMLElement>(focusable)) : null;
    const target = preferred ?? root ?? node.querySelector<HTMLElement>("input, select, textarea") ?? node;
    target.focus({ preventScroll: true });
  }, [open, mounted, initialFocus, focusKey]);

  if (!mounted) return null;
  const shown = open && entered;

  function onKeyDown(event: React.KeyboardEvent<HTMLDivElement>) {
    if (event.key === "Escape") {
      event.stopPropagation();
      closeRef.current();
      return;
    }
    if (event.key !== "Tab" || !dialog.current) return;
    const items = [...dialog.current.querySelectorAll<HTMLElement>(focusable)].filter((item) => item.offsetParent !== null);
    if (items.length === 0) {
      event.preventDefault();
      return;
    }
    const first = items[0];
    const last = items[items.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === dialog.current)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  return createPortal(
    <div data-mov="" className="fixed inset-0 z-50 flex items-end justify-center overflow-hidden font-mov-sans text-mov-fg">
      <div
        aria-hidden="true"
        onClick={() => closeRef.current()}
        className={cx("absolute inset-0 bg-mov-backdrop transition-opacity duration-320", shown ? "opacity-100" : "opacity-0")}
      />
      <div
        ref={dialog}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={caption ? captionId : undefined}
        tabIndex={-1}
        onKeyDown={onKeyDown}
        className={cx(
          "relative -mb-12 flex max-h-[88vh] w-full max-w-[560px] flex-col gap-[22px] overflow-y-auto overscroll-contain rounded-t-mov-sheet bg-mov-sheet px-5 pt-3.5 pb-[calc(80px+env(safe-area-inset-bottom))] outline-none",
          shown
            ? "translate-y-0 transition-transform duration-640 ease-mov-bounce"
            : "translate-y-full transition-transform duration-300 ease-mov-exit",
          className,
        )}
      >
        <div aria-hidden="true" className="h-1 w-10 shrink-0 self-center rounded-full bg-mov-line" />
        <div className="flex items-start gap-3.5">
          {icon && <span className="mt-[3px] flex shrink-0 [&_svg]:size-7">{icon}</span>}
          <div className="flex min-w-0 flex-1 flex-col gap-0.5">
            <h2 id={titleId} className="font-mov-display text-mov-amount text-mov-fg">{title}</h2>
            {caption && <p id={captionId} className="text-sm font-medium text-mov-muted">{caption}</p>}
          </div>
          <RoundButton label={t("movies.sheet.close")} size="sm" tone="raised" onClick={() => closeRef.current()}>
            <X className="size-4" strokeWidth={2.5} aria-hidden="true" />
          </RoundButton>
        </div>
        {children}
      </div>
    </div>,
    document.body,
  );
}
