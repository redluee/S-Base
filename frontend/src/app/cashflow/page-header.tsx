import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { TEXT_BUTTON } from "./styles";

/** The title of a page with its one main action. */
export function PageHeader({ title, badge, subtitle, back, children }: {
  title: string;
  badge?: ReactNode;
  subtitle?: ReactNode;
  back?: { href: string; label: string };
  children?: ReactNode;
}) {
  return (
    <header className="space-y-1">
      {back && (
        <Link href={back.href} className={cn(TEXT_BUTTON, "-ml-2")}>
          <ArrowLeft className="size-4" aria-hidden="true" />
          {back.label}
        </Link>
      )}
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
        <div className="min-w-0 max-w-full">
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
            <h1 className="font-display text-[1.75rem] leading-tight text-balance text-foreground wrap-anywhere sm:text-3xl">
              {title}
            </h1>
            {badge}
          </div>
          {subtitle && <div className="mt-1 text-sm text-muted-foreground wrap-anywhere">{subtitle}</div>}
        </div>
        {children && <div className="flex flex-wrap items-center gap-2">{children}</div>}
      </div>
    </header>
  );
}
