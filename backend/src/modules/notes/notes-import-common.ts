import type { NotesChange, NotesContext, NotesDataByType, NotesType } from "../../shared/notes";
import type { NotesImportMapping } from "../../types/notes";
import type { NotesImportResult } from "../../types/notes-import";

export type ImportSource = "gsd" | "obsidian";
export type SourceMap = ReadonlyMap<string, string>;

export interface ImportPlan {
  changes: NotesChange[];
  sources: { sourceId: string; itemId: string }[];
  report: NotesImportResult;
}

export interface ChangeInput<T extends NotesType> {
  id: string;
  type: T;
  context: NotesContext | null;
  subcategory?: string | null;
  private?: boolean;
  createdAt: number;
  data: NotesDataByType[T];
}

export function makeChange<T extends NotesType>(input: ChangeInput<T>): NotesChange {
  return {
    id: input.id,
    type: input.type,
    baseRevision: 0,
    context: input.context,
    subcategory: input.subcategory ?? null,
    private: input.private ?? false,
    archivedAt: null,
    deletedAt: null,
    createdAt: input.createdAt,
    data: { ...input.data },
  };
}

export class IdAllocator {
  readonly sources: { sourceId: string; itemId: string }[] = [];
  readonly existing = new Set<string>();

  constructor(private readonly map: SourceMap) {}

  allocate(sourceId: string): string {
    const known = this.map.get(sourceId);
    const itemId = known ?? crypto.randomUUID();
    if (known) this.existing.add(itemId);
    this.sources.push({ sourceId, itemId });
    return itemId;
  }
}

export function buildReport(
  changes: NotesChange[],
  existing: ReadonlySet<string>,
  extra: Pick<NotesImportResult, "mappings" | "unfit" | "warnings"> &
    Partial<Pick<NotesImportResult, "attachmentsStored" | "unreferencedFiles">>,
  dryRun: boolean,
): NotesImportResult {
  const counts: Partial<Record<NotesType, number>> = {};
  let updated = 0;
  for (const change of changes) {
    counts[change.type] = (counts[change.type] ?? 0) + 1;
    if (existing.has(change.id)) updated += 1;
  }
  return {
    dryRun,
    counts,
    created: changes.length - updated,
    updated,
    mappings: extra.mappings,
    unfit: extra.unfit,
    warnings: extra.warnings,
    changedByUser: [],
    removedByUser: [],
    attachmentsStored: extra.attachmentsStored ?? 0,
    unreferencedFiles: extra.unreferencedFiles ?? [],
  };
}

export function contextMapping(
  sourceId: string,
  sourceLabel: string,
  target: "context" | "project",
  context: NotesContext | null,
): NotesImportMapping {
  return { sourceId, sourceLabel, targetType: "project", targetLabel: `${target}:${context ?? ""}` };
}

export interface ContextGuess {
  context: NotesContext;
  subcategory: string | null;
}

export function guessContext(name: string): ContextGuess {
  const n = name.toLowerCase();
  if (/minor/.test(n)) return { context: "college", subcategory: "minor" };
  if (/stage/.test(n)) return { context: "college", subcategory: "internship" };
  if (/school|college/.test(n)) return { context: "college", subcategory: null };
  if (/foto/.test(n)) return { context: "zzp", subcategory: "photography" };
  if (/\bit\b/.test(n)) return { context: "zzp", subcategory: "it" };
  if (/zzp/.test(n)) return { context: "zzp", subcategory: null };
  if (/werk|work/.test(n)) return { context: "work", subcategory: null };
  return { context: "private", subcategory: null };
}
