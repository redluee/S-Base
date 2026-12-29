"use client";

import type { ComponentProps, ReactNode } from "react";
import { t } from "@/lib/lang";
import { ApiError } from "@/lib/api/core";
import { mergePress, usePress } from "@/components/motion/use-press";

/** Joins class names. Do not use `cn()`/tailwind-merge with fin-* tokens: it confuses `text-fin-<size>` with colours. */
export function cx(...classes: (string | false | null | undefined)[]): string {
  return classes.filter(Boolean).join(" ");
}

export const panel = "rounded-fin-card bg-fin-surface p-5 text-fin-fg";
export const fieldLabelClass = "fin-eyebrow-sm flex min-w-0 flex-col gap-1.5 text-fin-muted";
const fieldBase =
  "fin-focus h-12 w-full min-w-0 rounded-fin-field border-0 text-fin-body font-semibold normal-case tracking-normal text-fin-fg [color-scheme:dark] placeholder:font-medium placeholder:text-fin-muted disabled:opacity-50";
/** Field background: `raised` inside a card/sheet (on fin-surface), `surface` directly on the page canvas. */
export type FieldTone = "raised" | "surface";
const fieldTones: Record<FieldTone, string> = { raised: "bg-fin-raised", surface: "bg-fin-surface" };

export const inputClass = `${fieldBase} bg-fin-raised px-3.5`;

/** Classes for a native `<select>` in the given tone. Prefer the `Select` component. */
export function selectVariant(tone: FieldTone = "raised"): string {
  return `${fieldBase} ${fieldTones[tone]} cursor-pointer px-3`;
}

/** Native select styled as a finance field. `tone="surface"` on the page canvas, `"raised"` (default) in cards/sheets. */
export function Select({ tone = "raised", className = "", ...props }: ComponentProps<"select"> & { tone?: FieldTone }) {
  return <select {...props} className={cx(selectVariant(tone), className)} />;
}

const actionVariants = {
  default: "bg-fin-accent font-bold text-fin-accent-ink",
  primary: "bg-fin-accent font-bold text-fin-accent-ink",
  secondary: "bg-fin-raised font-semibold text-fin-fg",
  outline: "bg-fin-raised font-semibold text-fin-fg",
  ghost: "bg-transparent font-semibold text-fin-subtle hover:bg-fin-raised hover:text-fin-fg",
  destructive: "border-[1.5px] border-fin-danger/45 bg-transparent font-semibold text-fin-danger",
  danger: "bg-fin-danger font-bold text-fin-danger-ink",
} as const;

const actionSizes = {
  default: "h-12 px-5 text-fin-body",
  sm: "h-11 px-[18px] text-sm",
  lg: "h-[52px] px-6 text-base",
  icon: "size-11",
} as const;

export type ActionVariant = keyof typeof actionVariants;

/** Pill button from the design with springy press feedback. Defaults to `type="button"`. */
export function Action({
  className = "",
  variant = "default",
  size = "default",
  type = "button",
  ...props
}: ComponentProps<"button"> & { variant?: ActionVariant; size?: keyof typeof actionSizes }) {
  const press = usePress(props.disabled);
  return (
    <button
      type={type}
      {...props}
      {...mergePress(press, props)}
      className={cx(
        "fin-press fin-focus inline-flex min-w-11 shrink-0 cursor-pointer items-center justify-center gap-2 rounded-full whitespace-nowrap disabled:cursor-not-allowed disabled:opacity-40 [&_svg]:shrink-0",
        actionVariants[variant],
        actionSizes[size],
        className,
      )}
    />
  );
}

/** Round icon button (stepper arrows, close, budget +/-). `label` becomes the accessible name. */
export function RoundButton({
  label,
  size = "md",
  tone = "surface",
  className = "",
  type = "button",
  children,
  ...props
}: Omit<ComponentProps<"button">, "aria-label"> & {
  label: string;
  size?: "sm" | "md" | "lg";
  tone?: "surface" | "raised";
}) {
  const press = usePress(props.disabled);
  return (
    <button
      type={type}
      aria-label={label}
      {...props}
      {...mergePress(press, props)}
      className={cx(
        "fin-press fin-focus flex shrink-0 cursor-pointer items-center justify-center rounded-full text-fin-fg disabled:cursor-not-allowed disabled:opacity-35",
        size === "sm" ? "size-11" : size === "md" ? "size-12" : "size-[52px]",
        tone === "surface" ? "bg-fin-surface" : "bg-fin-raised",
        className,
      )}
    >
      {children}
    </button>
  );
}

export function Field({ label, className = "", ...props }: ComponentProps<"input"> & { label: string }) {
  return (
    <label className={fieldLabelClass}>
      {label}
      <input className={cx(inputClass, className)} {...props} />
    </label>
  );
}

export function Notice({ children, error = false }: { children: ReactNode; error?: boolean }) {
  return (
    <p
      role={error ? "alert" : "status"}
      className={cx(
        "rounded-fin-tile px-4 py-3 text-sm leading-relaxed",
        error ? "bg-fin-danger-bg text-fin-danger-fg" : "bg-fin-surface text-fin-subtle",
      )}
    >
      {children}
    </p>
  );
}

/** Screen heading (h2, Space Grotesk 34px). One per screen. */
export function ScreenTitle({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <h2 className={cx("font-fin-display text-fin-title text-fin-strong", className)}>{children}</h2>;
}

/** Quiet centred line for an empty list ("Geen transacties gevonden."). */
export function EmptyNote({ children }: { children: ReactNode }) {
  return <p className="py-8 text-center text-fin-body text-fin-muted">{children}</p>;
}

export function errorText(error: unknown) {
  if (error instanceof ApiError && error.status === 403)
    return t("finance.forbidden");
  if (error instanceof ApiError && error.status === 401)
    return t("finance.sessionExpired");
  if (error instanceof ApiError) {
    if (error.key.startsWith("finance.") || error.key === "common.invalidRequest") return error.message;
    if (error.status === 404) return t("finance.notFound");
    return t("finance.failed");
  }
  const message = error instanceof Error ? error.message : "";
  return t(message.startsWith("finance.") ? message : "finance.failed");
}
