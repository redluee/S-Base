import { describe, expect, it } from "bun:test";
import type { PhotoFaceReview } from "@backend/types/photos";
import { CARDS_AHEAD, EMPTY_QUEUE, questionKey, reviewCards, reviewQueue, type ReviewQueue } from "./review-queue";

const ask = (face: string, person = "anna"): PhotoFaceReview => ({
  face: { id: face, assetId: `asset-${face}`, takenAt: "2024-01-01T10:00:00" },
  person: { id: person, name: person, faceId: null, count: 3, hidden: false },
});
const load = (queue: ReviewQueue, questions: PhotoFaceReview[], remaining = questions.length) =>
  reviewQueue(queue, { type: "loaded", reviews: { questions, remaining } });
const faces = (queue: ReviewQueue) => queue.open.map((question) => question.face.id);

describe("reviewQueue", () => {
  const [a, b, c] = [ask("a"), ask("b"), ask("c")];
  const start = load(EMPTY_QUEUE, [a, b, c], 10);

  it("shows the next face at once and lets the answered one leave", () => {
    const next = reviewQueue(start, { type: "answered", question: a, answer: "yes" });
    expect(faces(next)).toEqual(["b", "c"]);
    expect(next.remaining).toBe(9);
    expect(reviewCards(next).map((card) => [card.question.face.id, card.answer])).toEqual([["a", "yes"], ["b", null], ["c", null]]);
    expect(reviewCards(reviewQueue(next, { type: "left", key: questionKey(a) }))).toHaveLength(2);
  });

  it("counts an answer once", () => {
    const next = reviewQueue(start, { type: "answered", question: a, answer: "yes" });
    expect(reviewQueue(next, { type: "answered", question: a, answer: "no" })).toBe(next);
  });

  it("ignores answered questions in an older reply and keeps the face in front", () => {
    const next = reviewQueue(start, { type: "answered", question: a, answer: "no" });
    const reloaded = load(next, [a, c, b, ask("d")], 10);
    expect(faces(reloaded)).toEqual(["b", "c", "d"]);
    expect(reloaded.remaining).toBe(9);
  });

  it("asks about the same face for someone else", () => {
    const next = reviewQueue(load(EMPTY_QUEUE, [a]), { type: "answered", question: a, answer: "no" });
    expect(load(next, [ask("a", "bea")]).open[0].person.id).toBe("bea");
  });

  it("brings a question back in front when saving failed", () => {
    const next = reviewQueue(start, { type: "answered", question: a, answer: "yes" });
    const failed = reviewQueue(next, { type: "failed", question: a });
    expect(faces(failed)).toEqual(["a", "b", "c"]);
    expect(failed.leaving).toEqual([]);
    expect(failed.remaining).toBe(10);
    expect(reviewQueue(failed, { type: "answered", question: a, answer: "yes" }).remaining).toBe(9);
  });

  it("keeps only a few cards in the page", () => {
    const many = load(EMPTY_QUEUE, Array.from({ length: 8 }, (_, index) => ask(String(index))));
    expect(reviewCards(many)).toHaveLength(CARDS_AHEAD + 1);
  });
});
