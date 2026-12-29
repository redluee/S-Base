"use client";

import { useCallback, useMemo, useState, type KeyboardEvent, type PointerEvent } from "react";

export interface PressProps {
  "data-pressed"?: "";
  onPointerDown: (event: PointerEvent<HTMLElement>) => void;
  onPointerUp: () => void;
  onPointerLeave: () => void;
  onPointerCancel: () => void;
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => void;
  onKeyUp: (event: KeyboardEvent<HTMLElement>) => void;
  onBlur: () => void;
}

/**
 * Springy press feedback: the element scales to 0.94 while held.
 * Spread the returned props on an element that also has the module's press class (`fin-press`, `mov-press`).
 */
export function usePress(disabled = false): PressProps {
  const [pressed, setPressed] = useState(false);
  const release = useCallback(() => setPressed(false), []);
  return useMemo(() => ({
    "data-pressed": pressed && !disabled ? "" : undefined,
    onPointerDown: (event: PointerEvent<HTMLElement>) => {
      if (!disabled && event.button === 0) setPressed(true);
    },
    onPointerUp: release,
    onPointerLeave: release,
    onPointerCancel: release,
    onKeyDown: (event: KeyboardEvent<HTMLElement>) => {
      if (!disabled && !event.repeat && (event.key === " " || event.key === "Enter")) setPressed(true);
    },
    onKeyUp: release,
    onBlur: release,
  }), [disabled, pressed, release]);
}

type Handler<E> = ((event: E) => void) | undefined;

/** Calls the press handler and then the caller's own handler of the same name. */
export function mergePress<P extends Partial<Record<keyof PressProps, unknown>>>(press: PressProps, props: P) {
  const call = <E,>(a: Handler<E>, b: unknown) => (event: E) => {
    a?.(event);
    (b as Handler<E>)?.(event);
  };
  return {
    "data-pressed": press["data-pressed"],
    onPointerDown: call(press.onPointerDown, props.onPointerDown),
    onPointerUp: call(press.onPointerUp, props.onPointerUp),
    onPointerLeave: call(press.onPointerLeave, props.onPointerLeave),
    onPointerCancel: call(press.onPointerCancel, props.onPointerCancel),
    onKeyDown: call(press.onKeyDown, props.onKeyDown),
    onKeyUp: call(press.onKeyUp, props.onKeyUp),
    onBlur: call(press.onBlur, props.onBlur),
  };
}
