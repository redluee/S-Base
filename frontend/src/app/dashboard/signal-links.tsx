import type { CSSProperties } from "react";
import { ModuleIcon } from "@/components/module-icon";
import { t } from "@/lib/lang";
import { moduleById } from "@/lib/modules";
import { cn } from "@/lib/utils";
import { ModuleLink } from "./module-link";
import type { Signal } from "./signals";

/** What needs attention, each linking to its module. Scrolls sideways on a phone instead of pushing the tiles down. */
export function SignalLinks({ signals }: { signals: Signal[] }) {
  return (
    <ul aria-label={t("dashboard.signals")} className="-mx-4 flex gap-2 overflow-x-auto px-4 [scrollbar-width:none] sm:mx-0 sm:flex-wrap sm:px-0">
      {signals.map((signal) => {
        const appModule = moduleById(signal.module);
        return (
          <li key={signal.text} style={{ "--module-color": appModule.accentColor } as CSSProperties} className="shrink-0">
            <ModuleLink
              module={appModule}
              className="flex min-h-11 items-center gap-2 rounded-full bg-black/65 pr-4 pl-3.5 text-[0.8125rem] font-medium whitespace-nowrap ring-1 ring-white/15 transition-colors outline-none ring-inset hover:bg-black/85 focus-visible:ring-2 focus-visible:ring-(--module-color) sm:min-h-10"
            >
              <ModuleIcon id={signal.module} className={cn("size-4", signal.urgent ? "text-destructive" : "text-(--module-color)")} />
              {signal.text}
            </ModuleLink>
          </li>
        );
      })}
    </ul>
  );
}
