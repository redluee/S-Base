"use client";

import { Check } from "lucide-react";
import { useCallback, useEffect, useRef } from "react";
import { haptic } from "@/components/motion/haptics";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { reviewKey, type ReviewAnswer } from "./people-logic";
import { reviewCards } from "./review-queue";
import { ReviewStack, type ReviewStackHandle } from "./review-stack";
import { useFaceReview } from "./use-face-review";

const PRESS = "min-h-12 flex-1 px-6 transition-[scale,background-color] duration-150 active:scale-97 sm:flex-none";

/** "Is this X?", one face at a time: buttons or J, N and S. */
export function FaceReview({ onSaved }: { onSaved: () => void }) {
  const { queue, front, answer: move, error } = useFaceReview(onSaved);
  const stack = useRef<ReviewStackHandle>(null);

  const answer = useCallback(
    (choice: ReviewAnswer) => {
      if (!move(choice)) return;
      haptic("tick");
      if (choice === "yes") stack.current?.land();
    },
    [move],
  );

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const choice = reviewKey(event);
      if (!choice) return;
      event.preventDefault();
      answer(choice);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [answer]);

  const shown = front ?? queue.leaving.at(-1)?.question;
  if (!shown) {
    if (error) return <InlineAlert>{error}</InlineAlert>;
    return queue.remaining === 0 && queue.answered.size > 0 ? (
      <p role="status" className="rounded-2xl bg-card p-5 text-sm">{t("photos.review.finished")}</p>
    ) : null;
  }

  const name = shown.person.name ?? t("photos.review.samePerson");
  return (
    <section aria-label={t("photos.review.title")} className="flex flex-col gap-4 overflow-clip rounded-2xl bg-card p-4 ring-1 ring-foreground/10 sm:flex-row sm:items-center sm:p-6">
      <ReviewStack ref={stack} cards={reviewCards(queue)} />
      <div className="flex min-w-0 flex-col gap-3">
        <h2 className="text-xl font-semibold text-balance">{t("photos.review.question", { name })}</h2>
        <p className="text-sm text-muted-foreground tabular-nums">
          {new Date(shown.face.takenAt).toLocaleDateString("nl-NL", { month: "long", year: "numeric" })}
          {" · "}
          {t("photos.review.remaining", { count: String(queue.remaining) })}
        </p>
        <InlineAlert>{error}</InlineAlert>
        <div className="flex flex-wrap gap-2">
          <Button className={`${PRESS} bg-brand text-zinc-950 hover:bg-brand-hover`} onClick={() => answer("yes")} aria-keyshortcuts="j">
            <Check />
            {t("photos.review.yes")}
          </Button>
          <Button variant="secondary" className={PRESS} onClick={() => answer("no")} aria-keyshortcuts="n">
            {t("photos.review.no")}
          </Button>
          <Button variant="outline" className={PRESS} onClick={() => answer("skip")} aria-keyshortcuts="s">
            {t("photos.review.skip")}
          </Button>
        </div>
        <p className="hidden text-xs text-muted-foreground sm:block">{t("photos.review.keys")}</p>
      </div>
    </section>
  );
}
