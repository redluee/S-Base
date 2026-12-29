import Link from "next/link";
import type { ComponentType } from "react";
import { cn } from "@/lib/utils";

const TONES = {
  neutral: "hover:bg-zinc-800 hover:text-zinc-200",
  view: "hover:bg-blue-500/10 hover:text-blue-400",
  positive: "hover:bg-brand/10 hover:text-brand",
  danger: "hover:bg-rose-500/10 hover:text-rose-400",
} as const;

interface IconActionProps {
  icon: ComponentType<{ className?: string }>;
  label: string;
  /** What the action is about, so a screen reader can tell the rows of a list apart. */
  subject?: string;
  tone?: keyof typeof TONES;
  href?: string;
  newTab?: boolean;
  onClick?: () => void;
  disabled?: boolean;
  busy?: boolean;
}

export function IconAction({ icon: Icon, label, subject, tone = "neutral", href, newTab, onClick, disabled, busy }: IconActionProps) {
  const shared = {
    title: label,
    "aria-label": subject ? `${label}: ${subject}` : label,
    className: cn(
      "flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-lg text-zinc-400 transition-colors focus-visible:ring-2 focus-visible:ring-brand focus-visible:outline-none disabled:cursor-default disabled:opacity-50 sm:size-8",
      TONES[tone],
    ),
  };
  const icon = busy ? (
    <span className="size-3.5 animate-spin rounded-full border-2 border-current border-t-transparent" />
  ) : (
    <Icon className="size-4 sm:size-3.5" />
  );
  if (href && newTab) {
    return (
      <a {...shared} href={href} target="_blank" rel="noopener noreferrer">
        {icon}
      </a>
    );
  }
  if (href) {
    return (
      <Link {...shared} href={href}>
        {icon}
      </Link>
    );
  }
  return (
    <button {...shared} type="button" onClick={onClick} disabled={disabled || busy}>
      {icon}
    </button>
  );
}
