"use client";

import { ArrowRightLeft, ChevronDown, LogOut, Settings, User } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { useAppearance } from "@/components/appearance";
import { useStopImpersonation } from "@/components/impersonation-banner";
import { ThemeSwitch } from "@/components/theme-switch";
import { api, type AuthUser } from "@/lib/api";
import { t } from "@/lib/lang";

export function UserMenu({ user }: { user: AuthUser }) {
  const router = useRouter();
  const { scheme } = useAppearance();
  const [open, setOpen] = useState(false);
  const { stop: handleStopImpersonation, isStopping, error } = useStopImpersonation();
  const menu = useRef<HTMLDivElement>(null);
  const { username, isImpersonated, impersonatedBy } = user;

  useEffect(() => {
    if (!open) return;
    function handlePointer(event: MouseEvent) {
      if (menu.current && !menu.current.contains(event.target as Node)) setOpen(false);
    }
    function handleKey(event: KeyboardEvent) {
      if (event.key === "Escape") setOpen(false);
    }
    document.addEventListener("mousedown", handlePointer);
    document.addEventListener("keydown", handleKey);
    return () => {
      document.removeEventListener("mousedown", handlePointer);
      document.removeEventListener("keydown", handleKey);
    };
  }, [open]);

  async function handleLogout() {
    await api.logout();
    router.push("/");
    router.refresh();
  }

  return (
    <div className="relative" ref={menu}>
      <button
        type="button"
        onClick={() => setOpen(!open)}
        aria-expanded={open}
        aria-label={t("common.accountMenu", { username })}
        className="flex min-h-11 min-w-11 cursor-pointer items-center justify-center gap-2 rounded-full border border-border bg-zinc-900 px-2.5 transition-colors duration-150 hover:bg-zinc-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-brand"
      >
        <span
          className={`flex size-6 items-center justify-center rounded-full border ${
            isImpersonated
              ? "border-amber-500/40 bg-amber-500/15 text-amber-400"
              : "border-brand/20 bg-brand/10 text-brand"
          }`}
        >
          <User className="size-3.5" aria-hidden="true" />
        </span>
        <span className="hidden text-xs font-semibold text-zinc-300 sm:inline">{username}</span>
        <ChevronDown
          aria-hidden="true"
          className={`hidden size-3 text-zinc-500 transition-transform duration-200 sm:block ${open ? "rotate-180" : ""}`}
        />
      </button>

      {open && (
        <div data-theme={scheme} className="absolute top-full right-0 z-50 mt-2 w-64 origin-top-right rounded-xl border border-zinc-800 bg-zinc-900 py-1.5 text-foreground shadow-2xl duration-150 animate-in fade-in slide-in-from-top-2">
          <div className="px-3.5 py-2 text-xs">
            <p className="text-zinc-400">{t("Logged in as")}</p>
            <p className="mt-0.5 truncate font-semibold text-zinc-100">{username}</p>
            {isImpersonated && impersonatedBy && (
              <span className="mt-1 inline-block rounded border border-amber-500/20 bg-amber-500/10 px-1.5 py-0.5 text-[11px] text-amber-400">
                {t("by {admin}", { admin: impersonatedBy })}
              </span>
            )}
          </div>
          <ThemeSwitch className="mx-2.5 my-1" />
          <Link
            href="/settings"
            onClick={() => setOpen(false)}
            className="flex min-h-11 items-center gap-2 px-3.5 text-xs font-medium text-zinc-200 transition-colors hover:bg-zinc-800/60 hover:text-white"
          >
            <Settings className="size-3.5" aria-hidden="true" />
            {t("appearance.settings")}
          </Link>
          {isImpersonated && (
            <button
              type="button"
              onClick={handleStopImpersonation}
              disabled={isStopping}
              className="flex min-h-11 w-full cursor-pointer items-center gap-2 px-3.5 text-left text-xs font-medium text-amber-400 transition-colors hover:bg-amber-500/10 hover:text-amber-300 disabled:opacity-50"
            >
              <ArrowRightLeft className="size-3.5" aria-hidden="true" />
              {isStopping ? t("Returning to admin...") : t("Stop impersonation")}
            </button>
          )}
          {error && (
            <p role="alert" className="px-3.5 pb-2 text-xs text-red-400">
              {error}
            </p>
          )}
          {process.env.NODE_ENV !== "production" && (
            <button
              type="button"
              onClick={handleLogout}
              className="flex min-h-11 w-full cursor-pointer items-center gap-2 px-3.5 text-left text-xs font-medium text-red-400 transition-colors hover:bg-zinc-800/60 hover:text-red-300"
            >
              <LogOut className="size-3.5" aria-hidden="true" />
              {t("Logout")}
            </button>
          )}
        </div>
      )}
    </div>
  );
}
