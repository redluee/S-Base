import { normalizeSearchString } from "@backend/shared/search";
import type { PhotoPerson } from "@backend/types/photos";

export function sameName(a: string | null, b: string): boolean {
  return a !== null && normalizeSearchString(a.trim()) === normalizeSearchString(b.trim());
}

/** Named people for the autocomplete, those whose name starts with the input first. */
export function matchPeople(people: PhotoPerson[], query: string): PhotoPerson[] {
  const wanted = normalizeSearchString(query.trim());
  const named = people.filter((person) => person.name && normalizeSearchString(person.name).includes(wanted));
  const starts = (person: PhotoPerson) => normalizeSearchString(person.name!).startsWith(wanted);
  return [...named.filter(starts), ...named.filter((person) => !starts(person))];
}

/** Named people first and unnamed ones apart, both by number of photos. */
export function groupPeople(people: PhotoPerson[]): { named: PhotoPerson[]; unnamed: PhotoPerson[] } {
  const sorted = [...people].sort((a, b) => b.count - a.count);
  return { named: sorted.filter((person) => person.name), unnamed: sorted.filter((person) => !person.name) };
}

export type ReviewAnswer = "yes" | "no" | "skip";

const REVIEW_KEYS: Record<string, ReviewAnswer> = { j: "yes", n: "no", s: "skip" };

/** The answer a key press stands for; nothing while typing, with a modifier or on auto-repeat. */
export function reviewKey(event: {
  key: string;
  repeat?: boolean;
  ctrlKey?: boolean;
  metaKey?: boolean;
  altKey?: boolean;
  target?: EventTarget | null;
}): ReviewAnswer | null {
  if (event.repeat || event.ctrlKey || event.metaKey || event.altKey) return null;
  const tag = (event.target as { tagName?: string } | null)?.tagName;
  if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return null;
  return REVIEW_KEYS[event.key.toLowerCase()] ?? null;
}
