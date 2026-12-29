type Json = Record<string, unknown>;

export interface ImportedSprint {
  data: Json;
  sprintNumber: string;
  name: string;
}

export type ImportFile =
  | { kind: "invalid" }
  | { kind: "story" }
  | { kind: "sprints"; sprints: ImportedSprint[] };

const isObject = (value: unknown): value is Json => typeof value === "object" && value !== null && !Array.isArray(value);

function toSprint(data: Json): ImportedSprint {
  const sprint = isObject(data.sprint) ? data.sprint : data;
  const sprintNumber = String(sprint.sprintNumber ?? "").trim();
  return { data, sprintNumber, name: String(sprint.name ?? "").trim() || sprintNumber };
}

/** Reads an exported file: one sprint, or the list of sprints that the archive export writes. */
export function readImportFile(text: string): ImportFile {
  let parsed: unknown;
  try {
    parsed = JSON.parse(text);
  } catch {
    return { kind: "invalid" };
  }
  const items = Array.isArray(parsed) ? parsed : [parsed];
  if (items.length === 0 || !items.every(isObject)) return { kind: "invalid" };
  if (items.some((item) => item.storyTypeCode && !item.stories && !item.sprintNumber)) return { kind: "story" };
  return { kind: "sprints", sprints: items.map(toSprint) };
}
