"use client";

import { Circle } from "lucide-react";
import { useMemo } from "react";
import { t } from "@/lib/lang";
import { openToTryItems } from "./action-helpers";
import { copyToTry } from "./copy-for-ai";
import { useStore } from "./store-context";
import { copyForAi, SectionTitle, type ToastState } from "./ui";

export function ToTryList({ onToast }: { onToast: (toast: ToastState) => void }) {
  const store = useStore();
  const items = useMemo(() => openToTryItems(store.items.values()), [store.items]);
  if (items.length === 0) return null;
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-between">
        <SectionTitle>{t("notes.day.toTry")}</SectionTitle>
        <button
          type="button"
          onClick={() => void copyForAi(copyToTry(store.items.values()), onToast)}
          className="min-h-11 rounded-lg px-3 text-sm text-brand hover:bg-foreground/[0.06]"
        >
          {t("notes.ai.copyToTry")}
        </button>
      </div>
      <ul className="flex flex-col gap-1">
        {items.map((item) => (
          <li key={item.id} className="flex items-center gap-1 rounded-xl bg-card pr-3 text-sm">
            <button
              type="button"
              aria-label={t("notes.project.check")}
              onClick={() => store.update(item, { data: { doneAt: Date.now() } })}
              className="grid size-11 shrink-0 place-items-center"
            >
              <Circle className="size-5 text-muted-foreground" />
            </button>
            {item.data.text}
          </li>
        ))}
      </ul>
    </div>
  );
}
