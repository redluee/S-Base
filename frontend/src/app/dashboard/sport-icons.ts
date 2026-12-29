import type { Sport } from "@backend/shared/workout";
import { Activity, Bike, Footprints, Goal, type LucideIcon, Mountain, Volleyball, Waves } from "lucide-react";

export const SPORT_ICONS: Record<Sport, LucideIcon> = {
  volleyball: Volleyball,
  padel: Activity,
  tennis: Activity,
  football: Goal,
  hockey: Goal,
  running: Footprints,
  cycling: Bike,
  swimming: Waves,
  climbing: Mountain,
  other: Activity,
};
