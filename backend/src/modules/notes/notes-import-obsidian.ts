import type { NotesImportReport } from "../../types/notes";
import { notImplemented } from "./notes-pending";
import type { NotesFiles } from "./notes-files";
import type { NotesSync } from "./notes-sync";

export class NotesImportObsidian {
  constructor(
    private readonly sync: NotesSync,
    private readonly files: NotesFiles,
  ) {}

  async run(_userId: number, _zip: unknown, _dryRun: boolean): Promise<NotesImportReport> {
    void this.sync;
    void this.files;
    return notImplemented();
  }
}
