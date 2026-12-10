import { isValidRating } from "@backend/shared/movies";

export type OnboardingAnswer =
  | { kind: "rate"; rating: number }
  | { kind: "seen" }
  | { kind: "skip" }
  | { kind: "dismiss" };

/** Keyboard shortcut of the onboarding flow: 1–5 rate, G seen without rating, N not seen, X not interested. */
export function onboardingAction(key: string): OnboardingAnswer | null {
  const rating = Number(key);
  if (key.length === 1 && isValidRating(rating)) return { kind: "rate", rating };
  switch (key.toLowerCase()) {
    case "g":
      return { kind: "seen" };
    case "n":
    case "arrowright":
      return { kind: "skip" };
    case "x":
      return { kind: "dismiss" };
    default:
      return null;
  }
}
