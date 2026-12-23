import type { CardSpec } from "../shared/card-spec";
import { OptionsSection } from "./options-section";
import { WishCardHead } from "./wish-card-head";

export const wishlistCardSpec: CardSpec = {
  features: { image: true, link: true, notes: true },
  Before: WishCardHead,
  After: OptionsSection,
};
