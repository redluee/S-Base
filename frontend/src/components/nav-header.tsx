"use client";

import { usePathname } from "next/navigation";
import Link from "next/link";
import Image from "next/image";
import type { CSSProperties, ReactNode } from "react";
import { t } from "@/lib/lang";
import { ModuleIcon } from "@/components/module-icon";
import { moduleForPath } from "@/lib/modules";
import type { AuthUser } from "@/lib/api";
import { ImpersonationBanner } from "@/components/impersonation-banner";
import { UserMenu } from "@/components/user-menu";

export function NavHeader({ user, search }: { user: AuthUser; search?: ReactNode }) {
  const pathname = usePathname();
  const { username, isImpersonated, impersonatedBy } = user;
  const current = moduleForPath(pathname);

  return (
    <>
      <a
        href="#main-content"
        className="sr-only focus-visible:not-sr-only focus-visible:fixed focus-visible:top-4 focus-visible:left-4 focus-visible:z-50 focus-visible:px-4 focus-visible:py-2 focus-visible:rounded-lg focus-visible:bg-zinc-900 focus-visible:border focus-visible:border-brand focus-visible:text-brand focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand focus-visible:font-semibold focus-visible:text-sm"
      >
        {t("Skip to content")}
      </a>
      {isImpersonated && impersonatedBy && (
        <ImpersonationBanner username={username} impersonatedBy={impersonatedBy} />
      )}
      <header className="flex items-center justify-between px-4 sm:px-6 py-4 border-b border-border bg-zinc-950/80 backdrop-blur-md sticky top-0 z-40">
        <div className="flex items-center gap-3">
          <Link href="/dashboard" className="flex min-h-11 min-w-11 items-center gap-2 font-display text-xl text-brand hover:opacity-85 transition-opacity whitespace-nowrap">
            <Image src="/logo.svg" alt="" width={48} height={18} />
            <span className="hidden sm:inline">S-Base</span>
            <span className="sr-only sm:hidden">S-Base</span>
          </Link>
          {current && (
            <Link
              href={current.href}
              aria-label={t(current.title)}
              style={{ "--module-color": current.accentColor } as CSSProperties}
              className="flex min-h-11 min-w-11 items-center justify-center gap-1.5 rounded-lg px-2.5 text-xs font-semibold text-[color-mix(in_oklab,var(--module-color)_var(--sb-accent-text,100%),var(--sb-foreground))] transition-colors hover:bg-(--module-color)/15 [&_svg]:size-3.5"
            >
              <ModuleIcon id={current.id} />
              <span className="hidden sm:inline">{t(current.title)}</span>
            </Link>
          )}
        </div>

        <div className="flex items-center gap-3">
          {search}

          <UserMenu user={user} />
        </div>
      </header>
    </>
  );
}
