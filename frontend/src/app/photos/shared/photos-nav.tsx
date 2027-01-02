"use client";

import { Search, Upload } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { openUpload } from "../upload/upload-store";
import { ActionButton } from "./icon-button";

const TABS = [
  { href: "/photos", label: "photos.timeline" },
  { href: "/photos/people", label: "photos.people" },
  { href: "/photos/map", label: "photos.map" },
  { href: "/photos/favorites", label: "photos.favorites" },
  { href: "/photos/trash", label: "photos.trash" },
] as const;

function SearchField() {
  const router = useRouter();
  const pathname = usePathname();
  const current = useSearchParams().get("q") ?? "";
  const [query, setQuery] = useState(pathname === "/photos/search" ? current : "");

  return (
    <form
      role="search"
      className="flex min-h-11 min-w-0 flex-1 items-center gap-2 rounded-xl bg-white/10 px-3.5 text-zinc-400 focus-within:outline-2 focus-within:outline-brand"
      onSubmit={(event) => {
        event.preventDefault();
        const target = `/photos/search?q=${encodeURIComponent(query.trim())}`;
        if (pathname === "/photos/search") router.replace(target);
        else router.push(target);
      }}
    >
      <Search aria-hidden="true" className="size-4.5 shrink-0" />
      <input
        type="search"
        enterKeyHint="search"
        value={query}
        onChange={(event) => setQuery(event.target.value)}
        aria-label={t("photos.search")}
        placeholder={t("photos.searchPlaceholder")}
        className="min-h-11 w-full min-w-0 bg-transparent text-base text-white outline-none light:placeholder:text-zinc-400"
      />
    </form>
  );
}

export function PhotosNav() {
  const pathname = usePathname();
  const active = (href: string) =>
    href === "/photos"
      ? pathname === href || pathname.startsWith("/photos/event/")
      : pathname.startsWith(href);

  return (
    <div className="mx-auto flex w-full max-w-[1240px] flex-col gap-2.5 px-4 pt-3 lg:flex-row lg:items-center lg:gap-4 lg:px-8">
      <nav aria-label={t("photos.title")} className="-mx-1 flex gap-0.5 overflow-x-auto px-1 [scrollbar-width:none]">
        {TABS.map((tab) => (
          <Link
            key={tab.href}
            href={tab.href}
            aria-current={active(tab.href) ? "page" : undefined}
            className={cn(
              "flex min-h-11 shrink-0 items-center rounded-lg px-2.5 text-sm font-medium whitespace-nowrap",
              active(tab.href) ? "bg-secondary text-white" : "text-zinc-300 hover:bg-white/10",
            )}
          >
            {t(tab.label)}
          </Link>
        ))}
      </nav>
      <div className="flex min-w-0 flex-1 gap-2.5">
        <Suspense fallback={<div className="min-h-11 flex-1 rounded-xl bg-white/10" />}>
          <SearchField />
        </Suspense>
        <ActionButton tone="primary" onClick={() => openUpload()}>
          <Upload />
          {t("photos.upload")}
        </ActionButton>
      </div>
    </div>
  );
}
