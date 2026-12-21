"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { Capture } from "../capture";
import { NotesProvider } from "../client";
import { captureInherit } from "../project-helpers";
import { useStore } from "../store-context";
import { extractLinks } from "../timeline-helpers";
import { Toast, type ToastState } from "../ui";

function ShareSaver({ text }: { text: string }) {
  const store = useStore();
  const router = useRouter();
  const saved = useRef(false);
  const [toast, setToast] = useState<ToastState | null>(null);

  useEffect(() => {
    const body = text.trim();
    if (!store.ready || !body || saved.current) return;
    saved.current = true;
    const inherited = captureInherit(null, null, store.lastContext);
    const created = store.create({
      type: "entry",
      context: inherited.context,
      subcategory: inherited.subcategory,
      private: inherited.private,
      data: { text: body, attachments: extractLinks(body), home: null, topics: [], pinned: false, journal: false },
    });
    setToast({ message: t("notes.capture.shared"), undo: () => store.remove(created) });
    router.replace("/notes/capture");
  }, [store, text, router]);

  return <Toast toast={toast} onClose={() => setToast(null)} />;
}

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
        <ShareSaver text={initialText} />
        <Capture defaultContext={null} />
      </main>
    </NotesProvider>
  );
}
