import type { NotesImportReport } from "./notes";

export interface NotesImportResult extends NotesImportReport {
  changedByUser: string[];
  removedByUser: string[];
  attachmentsStored: number;
  unreferencedFiles: string[];
}
