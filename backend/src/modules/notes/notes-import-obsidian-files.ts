import type { Attachment } from "../../shared/notes";
import { NOTES_FILE_EXTENSIONS } from "./notes-files";
import { attachmentKind } from "./notes-import-obsidian-parse";

export interface VaultFile {
  path: string;
  bytes: Uint8Array;
}

export type StoredFiles = ReadonlyMap<string, Attachment>;

const REFERENCE = /!\[\[([^\]\n]+)\]\]|!\[([^\]\n]*)\]\(([^)\n]+)\)|\[\[([^\]\n]+)\]\]/g;

function extensionOf(path: string): string {
  const name = path.split("/").pop() ?? "";
  return name.includes(".") ? (name.split(".").pop()?.toLowerCase() ?? "") : "";
}

function cleanTarget(raw: string): string {
  const target = (raw.split("|")[0] ?? "").split("#")[0] ?? "";
  const unwrapped = target.trim().replace(/^<(.*)>$/, "$1");
  try {
    return decodeURI(unwrapped);
  } catch {
    return unwrapped;
  }
}

function isFileTarget(target: string): boolean {
  const ext = extensionOf(target);
  return ext !== "" && ext !== "md" && !/^[a-z][a-z0-9+.-]*:/i.test(target);
}

export function fileName(path: string): string {
  return path.split("/").pop() ?? path;
}

export function isStorable(path: string): boolean {
  return NOTES_FILE_EXTENSIONS.includes(extensionOf(path));
}

export function resolveVaultFile(target: string, notePath: string, others: VaultFile[]): VaultFile | undefined {
  const wanted = target.replace(/^\.\//, "").toLowerCase();
  const folder = notePath.includes("/") ? notePath.slice(0, notePath.lastIndexOf("/") + 1).toLowerCase() : "";
  return (
    others.find((f) => f.path.toLowerCase() === wanted) ??
    others.find((f) => f.path.toLowerCase() === `${folder}${wanted}`) ??
    others.find((f) => fileName(f.path).toLowerCase() === fileName(wanted))
  );
}

function referencesOf(body: string): string[] {
  const found: string[] = [];
  for (const match of body.matchAll(REFERENCE)) {
    const target = cleanTarget(match[1] ?? match[3] ?? match[4] ?? "");
    if (isFileTarget(target)) found.push(target);
  }
  return found;
}

export function referencedFiles(notes: { path: string; body: string }[], others: VaultFile[]): VaultFile[] {
  const used = new Map<string, VaultFile>();
  for (const note of notes) {
    for (const target of referencesOf(note.body)) {
      const file = resolveVaultFile(target, note.path, others);
      if (file) used.set(file.path, file);
    }
  }
  return [...used.values()];
}

export interface RewrittenBody {
  text: string;
  attachments: Attachment[];
}

export function rewriteFileReferences(
  body: string,
  notePath: string,
  others: VaultFile[],
  stored: StoredFiles,
): RewrittenBody {
  const attachments = new Map<string, Attachment>();
  const text = body.replace(REFERENCE, (whole, embed?: string, alt?: string, href?: string, link?: string) => {
    const target = cleanTarget(embed ?? href ?? link ?? "");
    if (!isFileTarget(target)) return whole;
    const file = resolveVaultFile(target, notePath, others);
    const saved = file ? stored.get(file.path) : undefined;
    const alias = link?.split("|")[1] ?? "";
    const label = (alt ?? alias).trim() || fileName(target);
    if (!saved) return label;
    attachments.set(saved.url, saved);
    return `${saved.kind === "photo" ? "!" : ""}[${label}](${saved.url})`;
  });
  return { text, attachments: [...attachments.values()] };
}

export interface AttachmentSummary {
  warnings: string[];
  unfit: { sourceId: string; reason: string }[];
  unreferencedFiles: string[];
  attachmentsStored: number;
}

export function summarizeAttachments(
  notes: { path: string; body: string }[],
  others: VaultFile[],
  stored: StoredFiles,
  dryRun: boolean,
): AttachmentSummary {
  const referenced = referencedFiles(notes, others);
  const used = new Set(referenced.map((f) => f.path));
  const unfit = referenced
    .filter((f) => !isStorable(f.path))
    .map((f) => ({ sourceId: `obsidian:file:${f.path}`, reason: "notes.import.attachmentTypeNotAllowed" }));
  const warnings: string[] = [];
  const storable = referenced.filter((f) => isStorable(f.path));
  if (dryRun && storable.length > 0) warnings.push(`notes.import.attachmentsPending:${storable.length}`);
  if (!dryRun && stored.size > 0) warnings.push(`notes.import.attachmentsStored:${stored.size}`);
  const kinds = new Map<string, number>();
  for (const file of storable) kinds.set(attachmentKind(file.path), (kinds.get(attachmentKind(file.path)) ?? 0) + 1);
  for (const [kind, count] of kinds) warnings.push(`notes.import.attachmentKind:${kind}:${count}`);
  return {
    warnings,
    unfit,
    unreferencedFiles: others.filter((f) => !used.has(f.path)).map((f) => `obsidian:file:${f.path}`),
    attachmentsStored: stored.size,
  };
}
