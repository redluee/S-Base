"use client";

import type { ComponentProps, ReactNode } from "react";
import { Search } from "lucide-react";
import { t } from "@/lib/lang";
import { mergePress, usePress } from "./use-press";

/** Joins class names. Do not use `cn()`/tailwind-merge with mov-* tokens: it confuses `text-mov-<size>` with colours. */
export function cx(...classes: (string | false | null | undefined)[]): string {
  return classes.filter(Boolean).join(" ");
}

export const panel = "rounded-mov-card bg-mov-surface p-5 text-mov-fg";
export const fieldLabelClass = "mov-eyebrow-sm flex min-w-0 flex-col gap-1.5 text-mov-muted";
const fieldBase =
  "mov-focus h-12 w-full min-w-0 rounded-mov-field border-0 text-mov-body font-semibold normal-case tracking-normal text-mov-fg [color-scheme:dark] placeholder:font-medium placeholder:text-mov-muted disabled:opacity-50";
/** Field background: `raised` inside a card/sheet (on mov-surface), `surface` directly on the page canvas. */
export type FieldTone = "raised" | "surface";
const fieldTones: Record<FieldTone, string> = { raised: "bg-mov-raised", surface: "bg-mov-surface" };

export const inputClass = `${fieldBase} bg-mov-raised px-3.5`;

/** Classes for a native `<select>` in the given tone. Prefer the `Select` component. */
export function selectVariant(tone: FieldTone = "raised"): string {
  return `${fieldBase} ${fieldTones[tone]} cursor-pointer px-3`;
}

/** Native select styled as a movies field. `tone="surface"` on the page canvas, `"raised"` (default) in cards/sheets. */
export function Select({ tone = "raised", className = "", ...props }: ComponentProps<"select"> & { tone?: FieldTone }) {
  return <select {...props} className={cx(selectVariant(tone), className)} />;
}

const actionVariants = {
  default: "bg-mov-accent font-bold text-mov-accent-ink",
  primary: "bg-mov-accent font-bold text-mov-accent-ink",
  secondary: "bg-mov-raised font-semibold text-mov-fg",
  outline: "bg-mov-raised font-semibold text-mov-fg",
  ghost: "bg-transparent font-semibold text-mov-subtle hover:bg-mov-raised hover:text-mov-fg",
  destructive: "border-[1.5px] border-mov-danger/45 bg-transparent font-semibold text-mov-danger",
  danger: "bg-mov-danger font-bold text-mov-danger-ink",
} as const;

const actionSizes = {
  default: "h-12 px-5 text-mov-body",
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
        "mov-press mov-focus inline-flex min-w-11 shrink-0 cursor-pointer items-center justify-center gap-2 rounded-full whitespace-nowrap disabled:cursor-not-allowed disabled:opacity-40 [&_svg]:shrink-0",
        actionVariants[variant],
        actionSizes[size],
        className,
      )}
    />
  );
}

/** Round icon button (close, back, header actions). `label` becomes the accessible name. */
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
        "mov-press mov-focus flex shrink-0 cursor-pointer items-center justify-center rounded-full text-mov-fg disabled:cursor-not-allowed disabled:opacity-35",
        size === "sm" ? "size-11" : size === "md" ? "size-12" : "size-[52px]",
        tone === "surface" ? "bg-mov-surface" : "bg-mov-raised",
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
        "rounded-mov-tile px-4 py-3 text-sm leading-relaxed",
        error ? "bg-mov-danger-bg text-mov-danger-fg" : "bg-mov-surface text-mov-subtle",
      )}
    >
      {children}
    </p>
  );
}

/** Screen heading (h2, Space Grotesk 34px). One per screen. */
export function ScreenTitle({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <h2 className={cx("font-mov-display text-mov-title text-mov-strong", className)}>{children}</h2>;
}

/** Quiet centred line for an empty list ("Nog geen films."). */
export function EmptyNote({ children }: { children: ReactNode }) {
  return <p className="py-8 text-center text-mov-body text-mov-muted">{children}</p>;
}

/** The "+" glyph from the design: a soft disc with a plus. */
export function PlusDisc({ className = "size-[22px]" }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={className}>
      <circle cx="12" cy="12" r="10" fill="currentColor" opacity=".4" />
      <path d="M12 7.5v9M7.5 12h9" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
    </svg>
  );
}

/**
 * Screen header from the design: eyebrow, one h1, optional meta line, the round search button and the round "+"
 * (both open the search sheet; "+" with the log title). The "+" is hidden from 1024px, where the sidebar has "Film loggen".
 */
export function ScreenHeader({
  eyebrow,
  title,
  meta,
  onLog,
  onSearch,
  className = "",
}: {
  eyebrow: ReactNode;
  title: ReactNode;
  meta?: ReactNode;
  onLog: () => void;
  onSearch: () => void;
  className?: string;
}) {
  return (
    <header className={cx("flex items-start justify-between gap-4", className)}>
      <div className="flex min-w-0 flex-col gap-2.5">
        <span className="mov-eyebrow-sm text-mov-muted">{eyebrow}</span>
        <h1 className="font-mov-display text-[28px] leading-[1.12] font-bold tracking-[-0.01em] text-mov-fg lg:text-[clamp(28px,3.2vw,44px)]">
          {title}
        </h1>
        {meta && <div className="text-mov-meta text-mov-muted">{meta}</div>}
      </div>
      <div className="flex shrink-0 gap-2">
        <RoundButton label={t("movies.searchLabel")} size="sm" onClick={onSearch}>
          <Search className="size-5" strokeWidth={2.4} aria-hidden="true" />
        </RoundButton>
        <RoundButton label={t("movies.logMovieLabel")} size="sm" onClick={onLog} className="lg:hidden">
          <PlusDisc />
        </RoundButton>
      </div>
    </header>
  );
}
