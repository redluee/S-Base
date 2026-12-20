import type { NotesChange, NotesItem, NotesType } from "../shared/notes";

export type { NotesChange, NotesItem, NotesType };
export type { NotesContext, NotesDataByType, NotesItemOf } from "../shared/notes";

export interface NotesSyncRequest {
  deviceId: string;
  schemaVersion: number;
  since: number;
  changes: NotesChange[];
}

export type NotesChangeStatus = "accepted" | "conflict";

export interface NotesChangeResult {
  id: string;
  status: NotesChangeStatus;
  revision: number;
}

export interface NotesSyncResponse {
  seq: number;
  schemaVersion: number;
  items: NotesItem[];
  results: NotesChangeResult[];
  more: boolean;
  purged?: string[];
}

export interface NotesVersion {
  revision: number;
  baseRevision: number;
  deviceId: string;
  conflict: boolean;
  createdAt: number;
  item: NotesItem;
}

export interface NotesSearchHit {
  item: NotesItem;
  snippet: string;
}

export interface NotesFileResult {
  url: string;
  hash: string;
  size: number;
  name: string | null;
  mime: string | null;
  existing: boolean;
}

export type NotesExportKind = "full" | "safe";

export interface NotesImportMapping {
  sourceId: string;
  sourceLabel: string;
  targetType: NotesType;
  targetLabel: string;
}

export interface NotesImportReport {
  dryRun: boolean;
  counts: Partial<Record<NotesType, number>>;
  created: number;
  updated: number;
  mappings: NotesImportMapping[];
  unfit: { sourceId: string; reason: string }[];
  warnings: string[];
}

export interface NotesGsdCategoryChoice {
  categoryId: number;
  target: "context" | "project";
  context: "college" | "work" | "zzp" | "private" | null;
}
