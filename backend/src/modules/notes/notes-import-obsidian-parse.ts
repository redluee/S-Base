export interface ParsedNote {
  frontmatter: Map<string, string[]>;
  body: string;
}

function unquote(value: string): string {
  const v = value.trim();
  return v.length >= 2 && (v[0] === '"' || v[0] === "'") && v.endsWith(v[0] as string) ? v.slice(1, -1) : v;
}

export function parseFrontmatter(source: string): ParsedNote {
  const text = source.replace(/^\uFEFF/, "").replace(/\r\n/g, "\n");
  const frontmatter = new Map<string, string[]>();
  if (!text.startsWith("---\n")) return { frontmatter, body: text };
  const end = text.indexOf("\n---", 4);
  if (end === -1) return { frontmatter, body: text };
  const lines = text.slice(4, end).split("\n");
  let key: string | null = null;
  for (const line of lines) {
    const item = line.match(/^\s+-\s+(.*)$/) ?? (key && line.match(/^-\s+(.*)$/));
    if (item && key) {
      frontmatter.set(key, [...(frontmatter.get(key) ?? []), unquote(item[1] ?? "")]);
      continue;
    }
    const pair = line.match(/^([^\s:][^:]*):\s*(.*)$/);
    if (!pair) continue;
    key = (pair[1] ?? "").trim().toLowerCase();
    const raw = (pair[2] ?? "").trim();
    if (raw.startsWith("[") && raw.endsWith("]")) {
      frontmatter.set(
        key,
        raw
          .slice(1, -1)
          .split(",")
          .map((part) => unquote(part))
          .filter(Boolean),
      );
    } else frontmatter.set(key, raw ? [unquote(raw)] : []);
  }
  const rest = text.slice(end + 4);
  return { frontmatter, body: rest.replace(/^[^\n]*\n?/, "").replace(/^\n+/, "") };
}

export function frontmatterTags(note: ParsedNote): string[] {
  const values = note.frontmatter.get("tags") ?? note.frontmatter.get("tag") ?? [];
  return values
    .flatMap((value) => value.split(","))
    .map((value) => value.trim().replace(/^#/, ""))
    .filter(Boolean);
}

function stripCode(body: string): string {
  return body.replace(/```[\s\S]*?```/g, "").replace(/`[^`\n]*`/g, "");
}

export function inlineTags(body: string): string[] {
  const found: string[] = [];
  for (const match of stripCode(body).matchAll(/(?:^|\s)#([\p{L}][\p{L}\p{N}_/-]*)/gu)) found.push(match[1] ?? "");
  return found;
}

export function uniqueTags(tags: string[]): string[] {
  const seen = new Map<string, string>();
  for (const tag of tags) if (!seen.has(tag.toLowerCase())) seen.set(tag.toLowerCase(), tag);
  return [...seen.values()];
}

export interface OpenTask {
  title: string;
  dueDate: string | null;
}

export function openCheckboxes(body: string): OpenTask[] {
  const tasks: OpenTask[] = [];
  let fenced = false;
  for (const line of body.split("\n")) {
    if (/^\s*```/.test(line)) fenced = !fenced;
    if (fenced) continue;
    const match = line.match(/^\s*[-*+]\s+\[ \]\s+(.+)$/);
    if (!match) continue;
    const due = (match[1] ?? "").match(/📅\s*(\d{4}-\d{2}-\d{2})/);
    const title = (match[1] ?? "").replace(/📅\s*\d{4}-\d{2}-\d{2}/g, "").trim();
    if (title) tasks.push({ title, dueDate: due?.[1] ?? null });
  }
  return tasks;
}

export interface WikilinkStats {
  text: string;
  unresolved: number;
}

export function rewriteWikilinks(body: string, resolve: (name: string) => string | undefined): WikilinkStats {
  let unresolved = 0;
  const text = body.replace(/(!?)\[\[([^\]\n]+)\]\]/g, (whole, bang: string, inner: string) => {
    if (bang) return whole;
    const [target = "", alias] = inner.split("|");
    const name = (target.split("#")[0] ?? "").split("/").pop()?.trim() ?? "";
    const label = (alias ?? name).trim() || name;
    const id = name ? resolve(name.toLowerCase()) : undefined;
    if (id) return `[${label}](notes:${id})`;
    unresolved += 1;
    return label;
  });
  return { text, unresolved };
}

const AMSTERDAM = new Intl.DateTimeFormat("en-GB", { timeZone: "Europe/Amsterdam", hour: "2-digit", hourCycle: "h23" });

export function amsterdamNoon(date: string): number {
  const [y = 1970, m = 1, d = 1] = date.split("-").map(Number);
  const guess = Date.UTC(y, m - 1, d, 12);
  const hour = Number(AMSTERDAM.format(new Date(guess)));
  return guess - (hour - 12) * 3_600_000;
}

export function parseCreated(value: string | undefined, fallback: number): number {
  if (!value) return fallback;
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return amsterdamNoon(value);
  const parsed = Date.parse(value);
  return Number.isNaN(parsed) ? fallback : parsed;
}

export function attachmentKind(path: string): "photo" | "video" | "recording" | "file" {
  const ext = path.split(".").pop()?.toLowerCase() ?? "";
  if (["png", "jpg", "jpeg", "gif", "webp", "heic", "avif", "svg", "bmp"].includes(ext)) return "photo";
  if (["mp4", "mov", "webm", "mkv", "avi"].includes(ext)) return "video";
  if (["mp3", "m4a", "wav", "ogg", "flac", "opus", "aac"].includes(ext)) return "recording";
  return "file";
}
