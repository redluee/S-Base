import type { NotesGsdCategoryChoice, NotesImportReport } from "../../types/notes";
import { notImplemented } from "./notes-pending";
import type { NotesSync } from "./notes-sync";

export class NotesImportGsd {
  constructor(private readonly sync: NotesSync) {}

  run(_userId: number, _choices: NotesGsdCategoryChoice[], _dryRun: boolean): NotesImportReport {
    void this.sync;
    return notImplemented();
  }
}
