import { PHOTO_COLORS, type PhotoColor, type PhotoKind } from "../../shared/photos";
import type { PhotoSearchChip } from "../../types/photos";
import { fold, words } from "./photos-fold";

export interface NamedEntity {
  id: string;
  names: string[];
  label: string;
}

export interface SearchVocabulary {
  people: NamedEntity[];
  places: NamedEntity[];
  events: NamedEntity[];
}

export interface DateFilter {
  years: number[];
  ranges: [string, string][];
}

export interface ParsedQuery {
  colors: PhotoColor[];
  date: DateFilter;
  personIds: string[];
  placeIds: string[];
  eventIds: string[];
  kind: PhotoKind | null;
  favorite: boolean;
  rest: string[];
  chips: PhotoSearchChip[];
}

const INFLECTIONS: Record<PhotoColor, string[]> = {
  rood: ["rode"],
  oranje: [],
  geel: ["gele"],
  groen: ["groene"],
  blauw: ["blauwe"],
  paars: ["paarse"],
  roze: [],
  bruin: ["bruine"],
  wit: ["witte"],
  zwart: ["zwarte"],
};

const COLOR_WORDS = new Map<string, PhotoColor>(
  PHOTO_COLORS.flatMap((color) =>
    [color.key, color.en, ...INFLECTIONS[color.key]].map((word): [string, PhotoColor] => [word, color.key]),
  ),
);

const MONTHS = [
  ["januari", "january"],
  ["februari", "february"],
  ["maart", "march"],
  ["april"],
  ["mei", "may"],
  ["juni", "june"],
  ["juli", "july"],
  ["augustus", "august"],
  ["september"],
  ["oktober", "october"],
  ["november"],
  ["december"],
];

const monthRange = (month: number): [string, string] => {
  const key = String(month).padStart(2, "0");
  return [`${key}-01`, `${key}-31`];
};

const PERIODS: [string[], [string, string][]][] = [
  [["zomer", "zomers", "summer"], [["06-01", "08-31"]]],
  [["lente", "voorjaar", "spring"], [["03-01", "05-31"]]],
  [["herfst", "najaar", "autumn", "fall"], [["09-01", "11-30"]]],
  [
    ["winter"],
    [
      ["12-01", "12-31"],
      ["01-01", "02-29"],
    ],
  ],
  [["kerst", "kerstmis", "christmas", "xmas"], [["12-24", "12-26"]]],
  [
    ["oud en nieuw", "oudjaar", "oudejaarsavond", "nieuwjaar", "new year", "new years eve"],
    [
      ["12-31", "12-31"],
      ["01-01", "01-01"],
    ],
  ],
  [["sinterklaas", "pakjesavond"], [["12-05", "12-05"]]],
  [["koningsdag", "kingsday"], [["04-27", "04-27"]]],
  [["valentijn", "valentijnsdag", "valentine"], [["02-14", "02-14"]]],
  [["halloween"], [["10-31", "10-31"]]],
  ...MONTHS.map((names, index): [string[], [string, string][]] => [names, [monthRange(index + 1)]]),
];

const KINDS: Record<string, PhotoKind> = {
  video: "video",
  videos: "video",
  filmpje: "video",
  filmpjes: "video",
  foto: "image",
  fotos: "image",
  photo: "image",
  photos: "image",
  picture: "image",
  pictures: "image",
};

const FAVORITES = new Set(["favoriet", "favoriete", "favorieten", "favorite", "favorites", "favourite", "favourites"]);

const STOP_WORDS = new Set(
  "de het een van in op met en bij uit aan te mijn onze the a an of on at with and from my our s".split(" "),
);

interface Phrase {
  words: string[];
  apply: (result: ParsedQuery, text: string) => void;
}

function addUnique<T>(list: T[], value: T): boolean {
  if (list.includes(value)) return false;
  list.push(value);
  return true;
}

function entityPhrases(vocabulary: SearchVocabulary): Phrase[] {
  const groups = [
    ["person", vocabulary.people, (result: ParsedQuery) => result.personIds],
    ["place", vocabulary.places, (result: ParsedQuery) => result.placeIds],
    ["event", vocabulary.events, (result: ParsedQuery) => result.eventIds],
  ] as const;
  const phrases = new Map<
    string,
    { words: string[]; hits: { kind: (typeof groups)[number]; entity: NamedEntity }[] }
  >();
  for (const group of groups) {
    for (const entity of group[1]) {
      for (const name of entity.names) {
        const parts = words(name);
        if (parts.length === 0) continue;
        const key = parts.join(" ");
        const phrase = phrases.get(key) ?? { words: parts, hits: [] };
        phrase.hits.push({ kind: group, entity });
        phrases.set(key, phrase);
      }
    }
  }
  return [...phrases.values()].map(({ words: parts, hits }) => ({
    words: parts,
    apply: (result: ParsedQuery) => {
      const first = hits[0].kind[0];
      const wanted = hits.filter((hit) => (first === "person" ? hit.kind[0] === "person" : hit.kind[0] !== "person"));
      for (const { kind, entity } of wanted) addUnique(kind[2](result), entity.id);
      const chip: PhotoSearchChip = { kind: first, label: hits[0].entity.label };
      if (!result.chips.some((other) => other.kind === chip.kind && other.label === chip.label)) {
        result.chips.push(chip);
      }
    },
  }));
}

function fixedPhrases(year: number): Phrase[] {
  const date = (names: string[], apply: (result: ParsedQuery) => void): Phrase[] =>
    names.map((name) => ({
      words: words(name),
      apply: (result) => {
        apply(result);
        result.chips.push({ kind: "date", label: name });
      },
    }));
  return [
    ...PERIODS.flatMap(([names, ranges]) =>
      date(names, (result) => {
        result.date.ranges.push(...ranges);
      }),
    ),
    ...date(["vorig jaar", "last year"], (result) => {
      addUnique(result.date.years, year - 1);
    }),
    ...date(["dit jaar", "this year"], (result) => {
      addUnique(result.date.years, year);
    }),
  ];
}

function single(result: ParsedQuery, word: string, text: string): boolean {
  if (/^(19|20)\d{2}$/.test(word)) {
    if (addUnique(result.date.years, Number(word))) result.chips.push({ kind: "date", label: word });
    return true;
  }
  const color = COLOR_WORDS.get(word);
  if (color) {
    if (addUnique(result.colors, color)) result.chips.push({ kind: "color", label: color });
    return true;
  }
  if (Object.hasOwn(KINDS, word)) {
    result.kind = KINDS[word];
    result.chips.push({ kind: "kind", label: text });
    return true;
  }
  if (FAVORITES.has(word)) {
    result.favorite = true;
    result.chips.push({ kind: "kind", label: text });
    return true;
  }
  return STOP_WORDS.has(word);
}

export function parseQuery(query: string, vocabulary: SearchVocabulary, year: number): ParsedQuery {
  const result: ParsedQuery = {
    colors: [],
    date: { years: [], ranges: [] },
    personIds: [],
    placeIds: [],
    eventIds: [],
    kind: null,
    favorite: false,
    rest: [],
    chips: [],
  };
  const originals = query.replace(/['’]s\b/g, "s").match(/[\p{L}\p{N}\p{M}]+/gu) ?? [];
  const tokens = originals.map(fold);
  const phrases = [...entityPhrases(vocabulary), ...fixedPhrases(year)].sort((a, b) => b.words.length - a.words.length);
  let at = 0;
  while (at < tokens.length) {
    const phrase = phrases.find((candidate) => candidate.words.every((word, offset) => tokens[at + offset] === word));
    if (phrase) {
      const text = originals.slice(at, at + phrase.words.length).join(" ");
      const before = result.chips.length;
      phrase.apply(result, text);
      const added = result.chips[before];
      if (added?.kind === "date") added.label = text;
      at += phrase.words.length;
      continue;
    }
    if (!single(result, tokens[at], originals[at])) result.rest.push(originals[at]);
    at++;
  }
  if (result.rest.length > 0) result.chips.push({ kind: "content", label: result.rest.join(" ") });
  return result;
}
