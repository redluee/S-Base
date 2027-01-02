"use client";

import { LIST_KINDS } from "@backend/shared/lists";
import { TODO_PALETTE, type TodoColor } from "@backend/shared/todo";
import { readableColor } from "@/lib/readable-color";
import { t } from "@/lib/lang";
import { originFrom } from "@/components/motion/sheet-morph";
import { useListsUi } from "../lists-ui";
import { KindArt } from "../shared/kind-art";

const KIND_COLOR: Record<(typeof LIST_KINDS)[number], TodoColor> = {
  wishlist: "pink",
  checklist: "teal",
  collection: "amber",
};

export function EmptyState() {
  const ui = useListsUi();
  return (
    <div className="flex flex-col items-center pt-10 text-center motion-safe:animate-[todo-fade-up_300ms_cubic-bezier(0.23,1,0.32,1)]">
      <h2 className="font-display text-2xl text-foreground">{t("lists.empty.title")}</h2>
      <p className="mt-2 max-w-[36ch] text-sm text-pretty text-muted-foreground">{t("lists.empty.hint")}</p>
      <div className="mt-8 grid grid-cols-1 w-full max-w-[720px] gap-3 sm:grid-cols-3" role="group" aria-label={t("lists.sheet.kindTitle")}>
        {LIST_KINDS.map((kind) => (
          <button
            key={kind}
            type="button"
            onClick={(e) => ui.openListSheet(null, originFrom(e.currentTarget, getComputedStyle(e.currentTarget).backgroundColor), kind)}
            className="flex min-h-11 flex-col items-center gap-2 rounded-2xl bg-card p-5 ring-1 ring-foreground/[0.06] transition-[background-color,scale] duration-150 hover:bg-[color-mix(in_oklab,var(--card),var(--secondary))] active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
            style={{ color: readableColor(TODO_PALETTE[KIND_COLOR[kind]]) }}
          >
            <KindArt kind={kind} />
            <span className="text-base font-medium text-foreground">{t(`lists.kind.${kind}`)}</span>
            <span className="text-xs text-pretty text-muted-foreground">{t(`lists.kind.${kind}.hint`)}</span>
          </button>
        ))}
      </div>
    </div>
  );
}
