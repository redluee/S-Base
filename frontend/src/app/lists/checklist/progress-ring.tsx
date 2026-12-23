import { Check } from "lucide-react";
import { t } from "@/lib/lang";

interface Props {
  done: number;
  total: number;
  color: string;
}

export function ProgressRing({ done, total, color }: Props) {
  const radius = 34;
  const circumference = 2 * Math.PI * radius;
  const share = total === 0 ? 0 : done / total;
  const complete = total > 0 && done === total;
  return (
    <span
      role="img"
      aria-label={t("lists.checklist.progress", { done: String(done), total: String(total) })}
      className="relative flex size-[84px] shrink-0 items-center justify-center"
    >
      <svg viewBox="0 0 80 80" className="absolute inset-0 size-full -rotate-90" aria-hidden="true">
        <circle cx="40" cy="40" r={radius} fill="none" strokeWidth="6" className="stroke-foreground/10" />
        <circle
          cx="40"
          cy="40"
          r={radius}
          fill="none"
          strokeWidth="6"
          strokeLinecap="round"
          stroke={color}
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - share)}
          className="transition-[stroke-dashoffset] duration-500 ease-[cubic-bezier(0.23,1,0.32,1)] motion-reduce:transition-none"
        />
      </svg>
      {complete ? (
        <Check className="size-8 motion-safe:animate-[todo-check-pop_320ms_cubic-bezier(0.23,1,0.32,1)]" style={{ color }} strokeWidth={3} aria-hidden="true" />
      ) : (
        <span className="text-lg font-medium text-foreground tabular-nums" aria-hidden="true">
          {done}
          <span className="text-sm text-muted-foreground">/{total}</span>
        </span>
      )}
    </span>
  );
}
