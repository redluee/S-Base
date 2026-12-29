import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { UndoButton } from "./undo-button";

export function FabBar({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <div className={cn("pointer-events-none stick-bottom fixed inset-x-0 bottom-0 z-30 mx-auto flex w-full max-w-[640px] items-end justify-between px-4 pb-[max(1.25rem,env(safe-area-inset-bottom))] lg:max-w-[880px]", className)}>
      <div className="pointer-events-auto">
        <UndoButton />
      </div>
      {children}
    </div>
  );
}
