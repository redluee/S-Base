import { NotesExport } from "./notes-export";
import { NotesFiles } from "./notes-files";
import { NotesImportGsd } from "./notes-import-gsd";
import { NotesImportObsidian } from "./notes-import-obsidian";
import { NotesSearch } from "./notes-search";
import { NotesSync } from "./notes-sync";

export class NotesService {
  readonly search = new NotesSearch();
  readonly sync = new NotesSync(this.search);
  readonly files = new NotesFiles();
  readonly exports = new NotesExport();
  readonly importGsd = new NotesImportGsd(this.sync);
  readonly importObsidian = new NotesImportObsidian(this.sync, this.files);
}
