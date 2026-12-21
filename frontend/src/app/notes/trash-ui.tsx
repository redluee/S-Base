"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { t } from "@/lib/lang";
import { NotesOfflineError } from "./engine/notes-items";

export function purgeErrorMessage(error: unknown): string {
  return error instanceof NotesOfflineError ? t("notes.trash.offline") : apiErrorMessage(error, "notes.trash.purgeFailed");
}

export function TrashPage({ title, hint, children }: { title: string; hint: string; children: ReactNode }) {
  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-5 px-4 py-4 pb-[calc(96px+env(safe-area-inset-bottom))]">
      <header className="flex items-center gap-2">
        <Link
          href="/notes?screen=spaces"
          aria-label={t("notes.trash.back")}
          className="grid size-11 place-items-center rounded-lg hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
        >
          <ArrowLeft className="size-5" />
        </Link>
        <h1 className="font-display text-xl">{title}</h1>
      </header>
      <p className="text-sm text-muted-foreground">{hint}</p>
      {children}
    </div>
  );
}

export const rowButton =
  "inline-flex min-h-11 shrink-0 items-center rounded-lg px-3 text-sm font-medium hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand";
