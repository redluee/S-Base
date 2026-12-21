import { unzipSync } from "fflate";
import { ValidationError } from "../../utils/errors";
import type { NotesImportResult } from "../../types/notes-import";
import { applyImportPlan, loadSourceMap } from "./notes-import-apply";
import { planObsidianImport, type VaultFile } from "./notes-import-obsidian-plan";
import type { NotesFiles } from "./notes-files";
import type { NotesSync } from "./notes-sync";

export function unzipVault(bytes: Uint8Array): VaultFile[] {
  try {
    return Object.entries(unzipSync(bytes)).map(([path, data]) => ({ path, bytes: data }));
  } catch {
    throw new ValidationError("notes.importInvalidZip");
  }
}

export class NotesImportObsidian {
  constructor(
    private readonly sync: NotesSync,
    private readonly files: NotesFiles,
  ) {}

  async run(userId: number, zip: File, dryRun: boolean): Promise<NotesImportResult> {
    void this.files;
    const files = unzipVault(new Uint8Array(await zip.arrayBuffer()));
    const plan = planObsidianImport(files, loadSourceMap(userId, "obsidian"), dryRun);
    return applyImportPlan(this.sync, userId, "obsidian", plan);
  }
}
