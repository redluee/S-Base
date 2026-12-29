"use client";

import { Check } from "lucide-react";
import { useImperativeHandle, useRef, type Ref } from "react";
import { EASE_OUT } from "@/components/motion/choreography";
import { prefersReducedMotion } from "@/components/motion/use-reduced-motion";
import { cn } from "@/lib/utils";
import type { ReviewAnswer } from "./people-logic";
import { FaceImage } from "./person-card";
import type { ReviewCard } from "./review-queue";

/** When a face that got a yes reaches the known face next to it. */
const LANDING_MS = 170;

const CARD = "absolute inset-0 rounded-xl motion-reduce:translate-none motion-reduce:rotate-none motion-reduce:scale-none";
const EASE = "ease-[cubic-bezier(0.23,1,0.32,1)]";
const WAITING = "scale-90 opacity-0";
const FRONT = `z-10 transition-[scale,rotate,translate,opacity] duration-200 ${EASE}`;
const LEAVING: Record<ReviewAnswer, string> = {
  yes: "z-20 -translate-x-[calc(100%+0.5rem)] scale-90 opacity-0 [transition:translate_260ms_cubic-bezier(0.23,1,0.32,1),scale_260ms_cubic-bezier(0.23,1,0.32,1),opacity_140ms_linear_140ms]",
  no: `z-20 translate-x-1/3 translate-y-6 rotate-8 opacity-0 transition-[translate,rotate,opacity] duration-240 ${EASE}`,
  skip: `z-20 scale-90 opacity-0 transition-[scale,opacity] duration-160 ${EASE}`,
};

export interface ReviewStackHandle {
  /** The known face takes in the one that slides onto it. */
  land: () => void;
}

/** The known face with the faces to judge next to it: a yes slides onto the known face, a no falls away. */
export function ReviewStack({ cards, ref }: { cards: ReviewCard[]; ref: Ref<ReviewStackHandle> }) {
  const known = useRef<HTMLDivElement>(null);
  const mark = useRef<HTMLSpanElement>(null);

  useImperativeHandle(ref, () => ({
    land: () => {
      const timing = { delay: LANDING_MS, duration: 320, easing: EASE_OUT };
      mark.current?.animate([{ opacity: 0 }, { opacity: 1, offset: 0.25 }, { opacity: 1, offset: 0.6 }, { opacity: 0 }], timing);
      if (prefersReducedMotion()) return;
      known.current?.animate([{ transform: "scale(1)" }, { transform: "scale(1.05)", offset: 0.3 }, { transform: "scale(1)" }], timing);
    },
  }), []);

  const front = cards.findIndex((card) => card.answer === null);
  const person = (cards[front] ?? cards.at(-1))?.question.person.id;
  const changedByYes = cards.some((card) => card.answer === "yes" && card.question.person.id !== person);
  const people = [...new Map(cards.map((card) => [card.question.person.id, card.question.person.faceId]))];

  return (
    <div className="grid grid-cols-2 gap-2 sm:w-80 sm:shrink-0">
      <div ref={known} className="relative aspect-square">
        {people.map(([id, faceId]) => (
          <div
            key={id}
            className={cn("absolute inset-0 transition-opacity duration-150", id === person ? "opacity-100" : "opacity-0")}
            style={{ transitionDelay: changedByYes ? `${LANDING_MS + 80}ms` : undefined }}
          >
            <FaceImage faceId={faceId} className="rounded-xl" />
          </div>
        ))}
        <span
          ref={mark}
          aria-hidden
          className="absolute inset-0 z-30 flex items-end justify-end rounded-xl p-2 opacity-0 ring-3 ring-brand"
        >
          <span className="rounded-full bg-brand p-1 text-zinc-950">
            <Check className="size-4" strokeWidth={3} />
          </span>
        </span>
      </div>
      <div className="relative aspect-square">
        {cards.map((card, index) => (
          <div
            key={card.key}
            data-review-card={card.answer ?? (index === front ? "front" : "waiting")}
            className={cn(CARD, card.answer ? LEAVING[card.answer] : index === front ? FRONT : WAITING)}
          >
            <FaceImage faceId={card.question.face.id} className="rounded-xl" />
          </div>
        ))}
      </div>
    </div>
  );
}
