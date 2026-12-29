import { cn } from "@/lib/utils";

export function WizardSteps({ steps, current }: { steps: string[]; current: number }) {
  return (
    <ol className="flex flex-wrap items-center gap-2 text-xs font-semibold">
      {steps.map((label, index) => {
        const position = index + 1;
        return (
          <li
            key={label}
            aria-current={position === current ? "step" : undefined}
            className={cn(
              "rounded-md px-2.5 py-1 whitespace-nowrap transition-colors",
              position <= current ? "bg-brand text-zinc-950" : "bg-zinc-800 text-zinc-400",
            )}
          >
            {position}. {label}
          </li>
        );
      })}
    </ol>
  );
}
