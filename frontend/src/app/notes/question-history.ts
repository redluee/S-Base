import type { NotesVersion } from "@backend/types/notes";

export interface Wording {
  text: string;
  at: number;
}

/** Earlier wordings of a question, newest first, without repeats and without the current text. */
export function previousWordings(versions: readonly NotesVersion[], current: string): Wording[] {
  const seen = new Set([current.trim()]);
  const out: Wording[] = [];
  for (const version of [...versions].sort((a, b) => b.revision - a.revision)) {
    if (version.item.type !== "question") continue;
    const text = version.item.data.text.trim();
    if (!text || seen.has(text)) continue;
    seen.add(text);
    out.push({ text, at: version.createdAt });
  }
  return out;
}
