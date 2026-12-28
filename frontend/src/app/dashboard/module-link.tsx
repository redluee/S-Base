"use client";

import Link from "next/link";
import { type ReactNode, useRef } from "react";
import { ModuleBadge } from "@/components/module-icon";
import { useModuleTransition } from "@/components/module-transition-provider";
import { t } from "@/lib/lang";
import type { AppModule } from "@/lib/modules";

/** Link that opens a module: internal modules grow out of the link, external ones open in a new tab. */
export function ModuleLink({ module, children, className, label }: {
  module: AppModule;
  children?: ReactNode;
  className: string;
  label?: string;
}) {
  const link = useRef<HTMLAnchorElement>(null);
  const pointerNavigation = useRef(false);
  const begin = useModuleTransition();

  if (module.external) {
    return (
      <a href={module.href} target="_blank" rel="noopener noreferrer" className={className} aria-label={label}>
        {children}
      </a>
    );
  }
  return (
    <Link
      ref={link}
      href={module.href}
      className={className}
      aria-label={label}
      onClick={(event) => { pointerNavigation.current = event.detail > 0; }}
      onNavigate={() => {
        if (!link.current || !pointerNavigation.current) return;
        begin({
          title: t(module.title),
          subtitle: t(module.subtitle),
          icon: <ModuleBadge id={module.id} size="lg" />,
          rect: link.current.getBoundingClientRect(),
        });
      }}
    >
      {children}
    </Link>
  );
}
