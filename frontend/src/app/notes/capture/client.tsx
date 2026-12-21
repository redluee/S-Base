"use client";

import Link from "next/link";
import { t } from "@/lib/lang";
import { Capture } from "../capture";
import { NotesProvider } from "../client";

export function CaptureClient({ userId, initialText }: { userId: number; initialText: string }) {
  return (
    <NotesProvider userId={userId}>
      <main className="mx-auto flex w-full max-w-2xl flex-col gap-3 px-4 py-4">
        <header className="flex items-center justify-between">
          <h1 className="font-display text-lg">{t("notes.capture.label")}</h1>
          <Link href="/notes?screen=timeline" className="inline-flex min-h-11 items-center px-3 text-sm text-muted-foreground">
            {t("notes.nav.timeline")}
          </Link>
        </header>
        <Capture defaultContext={null} initialText={initialText} />
      </main>
    </NotesProvider>
  );
}
