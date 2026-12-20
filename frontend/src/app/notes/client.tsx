"use client";

import { t } from "@/lib/lang";

export function NotesClient({ userId }: { userId: number }) {
  return (
    <main className="mx-auto max-w-3xl px-4 py-6" data-user={userId}>
      <h1 className="font-display text-2xl">{t("notes.title")}</h1>
    </main>
  );
}
