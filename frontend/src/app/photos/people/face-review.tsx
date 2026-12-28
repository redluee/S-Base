"use client";

import { Check } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import type { PhotoFaceReview } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { reviewKey, type ReviewAnswer } from "./people-logic";
import { FaceImage } from "./person-card";

/** "Is this X?", one face at a time: buttons or J, N and S. */
export function FaceReview({ onAnswered }: { onAnswered: () => void }) {
  const [review, setReview] = useState<PhotoFaceReview | null>();
  const [done, setDone] = useState(0);
  const skipped = useRef<string[]>([]);
  const busy = useRef(false);
  const { error, report, clear } = useActionError();

  const load = useCallback(async () => {
    try {
      setReview(await photosApi.faceReview(skipped.current));
    } catch (err) {
      report(err, "photos.review.loadFailed");
    }
  }, [report]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const answer = useCallback(
    async (choice: ReviewAnswer) => {
      if (!review || busy.current) return;
      busy.current = true;
      clear();
      try {
        if (choice === "skip") {
          skipped.current = [...skipped.current, review.face.id];
        } else {
          await photosApi.answerFace(review.face.id, review.person.id, choice === "yes");
          setDone((count) => count + 1);
          onAnswered();
        }
        await load();
      } catch (err) {
        report(err, "photos.review.saveFailed");
      } finally {
        busy.current = false;
      }
    },
    [review, load, onAnswered, clear, report],
  );

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const choice = reviewKey(event);
      if (!choice) return;
      event.preventDefault();
      void answer(choice);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [answer]);

  if (!review) {
    if (error) return <InlineAlert>{error}</InlineAlert>;
    return done > 0 ? <p role="status" className="rounded-2xl bg-card p-5 text-sm">{t("photos.review.finished")}</p> : null;
  }

  const name = review.person.name ?? t("photos.review.samePerson");
  return (
    <section aria-label={t("photos.review.title")} className="flex flex-col gap-4 rounded-2xl bg-card p-4 ring-1 ring-foreground/10 sm:flex-row sm:items-center sm:p-6">
      <div className="grid grid-cols-2 gap-2 sm:w-80 sm:shrink-0">
        <FaceImage faceId={review.person.faceId} className="rounded-xl" />
        <FaceImage faceId={review.face.id} className="rounded-xl" />
      </div>
      <div className="flex min-w-0 flex-col gap-3">
        <h2 className="text-xl font-semibold text-balance">{t("photos.review.question", { name })}</h2>
        <p className="text-sm text-muted-foreground">
          {new Date(review.face.takenAt).toLocaleDateString("nl-NL", { month: "long", year: "numeric" })}
          {" · "}
          {t("photos.review.remaining", { count: String(review.remaining) })}
        </p>
        <InlineAlert>{error}</InlineAlert>
        <div className="flex flex-wrap gap-2">
          <Button className="min-h-12 flex-1 bg-brand px-6 text-zinc-950 hover:bg-brand-hover sm:flex-none" onClick={() => answer("yes")} aria-keyshortcuts="j">
            <Check />
            {t("photos.review.yes")}
          </Button>
          <Button variant="secondary" className="min-h-12 flex-1 px-6 sm:flex-none" onClick={() => answer("no")} aria-keyshortcuts="n">
            {t("photos.review.no")}
          </Button>
          <Button variant="outline" className="min-h-12 flex-1 px-6 sm:flex-none" onClick={() => answer("skip")} aria-keyshortcuts="s">
            {t("photos.review.skip")}
          </Button>
        </div>
        <p className="hidden text-xs text-muted-foreground sm:block">{t("photos.review.keys")}</p>
      </div>
    </section>
  );
}
