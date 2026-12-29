export const IGNORED_SEARCH_CHARACTERS = [" ", "-", "/"] as const;

const ACCENTED: Record<string, string> = {
  a: "áàâäãå",
  c: "ç",
  e: "éèêë",
  i: "íìîï",
  n: "ñ",
  o: "óòôöõ",
  u: "úùûü",
  y: "ýÿ",
};

export const ACCENT_PAIRS: [accented: string, plain: string][] = Object.entries(ACCENTED).flatMap(([plain, letters]) =>
  [...letters, ...letters.toUpperCase()].map((letter): [string, string] => [letter, plain]),
);

const PLAIN_LETTERS = new Map(ACCENT_PAIRS);

export function normalizeSearchString(q: string): string {
  const text = IGNORED_SEARCH_CHARACTERS.reduce((value, char) => value.replaceAll(char, ""), q.normalize("NFC"));
  return [...text]
    .map((char) => PLAIN_LETTERS.get(char) ?? char)
    .join("")
    .toLowerCase();
}
