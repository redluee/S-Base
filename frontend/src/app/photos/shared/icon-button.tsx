import type { ComponentProps } from "react";
import { cn } from "@/lib/utils";

export function IconButton({ label, className, ...props }: ComponentProps<"button"> & { label: string }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      className={cn(
        "grid size-11 shrink-0 cursor-pointer place-items-center rounded-lg text-white hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-brand disabled:pointer-events-none disabled:opacity-40",
        className,
      )}
      {...props}
    />
  );
}

export function ActionButton({ tone = "neutral", className, ...props }: ComponentProps<"button"> & { tone?: Tone }) {
  return (
    <button
      type="button"
      className={cn(
        "inline-flex min-h-11 shrink-0 cursor-pointer items-center justify-center gap-2 rounded-lg px-4 text-sm font-medium whitespace-nowrap focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-50 [&_svg]:size-5",
        TONES[tone],
        className,
      )}
      {...props}
    />
  );
}

const TONES = {
  primary: "bg-brand text-zinc-950 hover:bg-brand-hover",
  neutral: "bg-secondary text-white hover:bg-zinc-700",
  outline: "border border-white/20 text-white hover:bg-white/10",
  danger: "border border-destructive/50 text-destructive hover:bg-destructive/10",
};
type Tone = keyof typeof TONES;
