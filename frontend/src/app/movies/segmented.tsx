"use client";

import type { CSSProperties } from "react";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

export interface SegmentedOption<T extends string> {
  value: T;
  label: string;
  /** Full name for assistive tech and the tooltip when `label` is a short form. */
  fullLabel?: string;
}

/**
 * Segmented control with a sliding thumb.
 * tone "accent": green thumb, dark ink (genre filter, stats period). tone "neutral": raised thumb (watchlist sort).
 */
export function Segmented<T extends string>({
  label,
  options,
  value,
  onChange,
  tone = "accent",
  disabled = false,
  className = "",
}: {
  label: string;
  options: SegmentedOption<T>[];
  value: T;
  onChange: (value: T) => void;
  tone?: "accent" | "neutral";
  disabled?: boolean;
  className?: string;
}) {
  const index = Math.max(0, options.findIndex((option) => option.value === value));
  const style = { "--mov-seg-count": options.length, gridTemplateColumns: `repeat(${options.length}, minmax(0, 1fr))` } as CSSProperties;
  return (
    <div role="group" aria-label={label} style={style} className={cx("relative grid rounded-full bg-mov-surface p-1", className)}>
      <div
        aria-hidden="true"
        style={{ transform: `translateX(${index * 100}%)` }}
        className={cx(
          "absolute inset-y-1 left-1 w-[calc((100%-8px)/var(--mov-seg-count))] rounded-full transition-transform duration-560 ease-mov-slide",
          tone === "accent" ? "bg-mov-accent" : "bg-mov-raised",
        )}
      />
      {options.map((option) => (
        <SegmentButton
          key={option.value}
          active={option.value === value}
          tone={tone}
          disabled={disabled}
          fullLabel={option.fullLabel}
          onSelect={() => {
            if (option.value !== value) onChange(option.value);
          }}
        >
          {option.label}
        </SegmentButton>
      ))}
    </div>
  );
}

function SegmentButton({ active, tone, disabled, fullLabel, onSelect, children }: {
  active: boolean;
  fullLabel?: string;
  tone: "accent" | "neutral";
  disabled: boolean;
  onSelect: () => void;
  children: string;
}) {
  const press = usePress(disabled || tone === "neutral");
  return (
    <button
      type="button"
      aria-pressed={active}
      aria-label={fullLabel}
      title={fullLabel}
      disabled={disabled}
      onClick={onSelect}
      {...mergePress(press, {})}
      className={cx(
        "mov-press mov-focus relative z-10 h-11 cursor-pointer truncate rounded-full px-1.5 text-sm font-semibold disabled:cursor-not-allowed",
        tone === "accent"
          ? active ? "text-mov-accent-ink" : "text-mov-seg"
          : active ? "text-mov-strong" : "text-mov-subtle",
      )}
    >
      {children}
    </button>
  );
}
