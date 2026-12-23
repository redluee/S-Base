import type { ReactNode } from "react";
import { UndoButton } from "./undo-button";

export function FabBar({ children }: { children: ReactNode }) {
  return (
    <div className="pointer-events-none fixed inset-x-0 bottom-0 z-[47] mx-auto flex w-full max-w-[640px] items-end justify-between px-4 pb-[max(1.25rem,env(safe-area-inset-bottom))] lg:max-w-[880px]">
      <div className="pointer-events-auto">
        <UndoButton />
      </div>
      {children}
    </div>
  );
}
