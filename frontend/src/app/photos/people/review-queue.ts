import type { PhotoFaceReview, PhotoFaceReviews } from "@backend/types/photos";
import type { ReviewAnswer } from "./people-logic";

/** Cards kept in the page besides the one in front, so their photos are loaded before they are needed. */
export const CARDS_AHEAD = 4;
/** A second answer this soon is a double click on the first one, not an answer to a face nobody has seen. */
export const DOUBLE_CLICK_MS = 200;

export interface ReviewCard {
  key: string;
  question: PhotoFaceReview;
  answer: ReviewAnswer | null;
}

export interface ReviewQueue {
  /** The open questions, the one in front first. */
  open: PhotoFaceReview[];
  /** Answered cards that are still moving out of view. */
  leaving: { question: PhotoFaceReview; answer: ReviewAnswer }[];
  /** Questions answered here, which an older reply of the server may still contain. */
  answered: ReadonlySet<string>;
  remaining: number;
}

export const EMPTY_QUEUE: ReviewQueue = { open: [], leaving: [], answered: new Set(), remaining: 0 };

export type ReviewEvent =
  | { type: "loaded"; reviews: PhotoFaceReviews }
  | { type: "answered"; question: PhotoFaceReview; answer: ReviewAnswer }
  | { type: "failed"; question: PhotoFaceReview }
  | { type: "left"; key: string };

/** The same face can come back for someone else, so a question is a face and a person. */
export const questionKey = (question: PhotoFaceReview) => `${question.face.id}:${question.person.id}`;

const without = (questions: PhotoFaceReview[], key: string) => questions.filter((question) => questionKey(question) !== key);

export function reviewQueue(queue: ReviewQueue, event: ReviewEvent): ReviewQueue {
  switch (event.type) {
    case "loaded": {
      const fresh = event.reviews.questions.filter((question) => !queue.answered.has(questionKey(question)));
      const stale = event.reviews.questions.length - fresh.length;
      const [front] = queue.open;
      const open = front ? [front, ...without(fresh, questionKey(front))] : fresh;
      return { ...queue, open, remaining: Math.max(open.length, event.reviews.remaining - stale) };
    }
    case "answered": {
      const key = questionKey(event.question);
      if (queue.answered.has(key)) return queue;
      return {
        ...queue,
        open: without(queue.open, key),
        leaving: [...queue.leaving, { question: event.question, answer: event.answer }],
        answered: new Set(queue.answered).add(key),
        remaining: Math.max(0, queue.remaining - 1),
      };
    }
    case "failed": {
      const key = questionKey(event.question);
      const answered = new Set(queue.answered);
      answered.delete(key);
      return {
        ...queue,
        open: [event.question, ...without(queue.open, key)],
        leaving: queue.leaving.filter((card) => questionKey(card.question) !== key),
        answered,
        remaining: queue.remaining + 1,
      };
    }
    case "left":
      return { ...queue, leaving: queue.leaving.filter((card) => questionKey(card.question) !== event.key) };
  }
}

/** Every card in the page. Answering keeps the order, so a card that is moving is never re-inserted. */
export function reviewCards(queue: ReviewQueue): ReviewCard[] {
  return [
    ...queue.leaving.map(({ question, answer }) => ({ key: questionKey(question), question, answer })),
    ...queue.open.slice(0, CARDS_AHEAD + 1).map((question) => ({ key: questionKey(question), question, answer: null })),
  ];
}
