"use client";

import { useCallback, useEffect, useReducer, useRef } from "react";
import type { PhotoFaceReview } from "@backend/types/photos";
import { photosApi } from "@/lib/api/photos";
import { useActionError } from "@/lib/use-action-error";
import type { ReviewAnswer } from "./people-logic";
import { CARDS_AHEAD, DOUBLE_CLICK_MS, EMPTY_QUEUE, questionKey, reviewQueue } from "./review-queue";

/** Long enough for the slowest card in `review-stack.tsx` to be out of view. */
const LEAVE_MS = 400;

/** Answers move on at once; saving them happens behind the scenes, one by one and in order. */
export function useFaceReview(onSaved: () => void) {
  const [queue, dispatch] = useReducer(reviewQueue, EMPTY_QUEUE);
  const { error, report, clear } = useActionError();
  const skipped = useRef<string[]>([]);
  const saving = useRef<Promise<void>>(Promise.resolve());
  const waiting = useRef(0);
  const answeredAt = useRef(-Infinity);

  const load = useCallback(async () => {
    try {
      dispatch({ type: "loaded", reviews: await photosApi.faceReview(skipped.current) });
    } catch (err) {
      report(err, "photos.review.loadFailed");
    }
  }, [report]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const save = useCallback(
    async (question: PhotoFaceReview, answer: ReviewAnswer, ahead: number) => {
      try {
        if (answer !== "skip") await photosApi.answerFace(question.face.id, question.person.id, answer === "yes");
      } catch (err) {
        dispatch({ type: "failed", question });
        report(err, "photos.review.saveFailed");
      }
      waiting.current -= 1;
      const settled = waiting.current === 0;
      if (settled || ahead <= CARDS_AHEAD) await load();
      if (settled && answer !== "skip") onSaved();
    },
    [load, onSaved, report],
  );

  const front = queue.open[0];
  const ahead = queue.open.length - 1;
  const answer = useCallback(
    (choice: ReviewAnswer): boolean => {
      const now = performance.now();
      if (!front || now - answeredAt.current < DOUBLE_CLICK_MS) return false;
      answeredAt.current = now;
      clear();
      if (choice === "skip") skipped.current = [...skipped.current, front.face.id];
      dispatch({ type: "answered", question: front, answer: choice });
      setTimeout(() => dispatch({ type: "left", key: questionKey(front) }), LEAVE_MS);
      waiting.current += 1;
      saving.current = saving.current.then(() => save(front, choice, ahead));
      return true;
    },
    [front, ahead, clear, save],
  );

  return { queue, front, answer, error };
}
