import { unzipSync } from "fflate";
import type { Attachment } from "../../shared/notes";
import type { NotesImportResult } from "../../types/notes-import";
import { ValidationError } from "../../utils/errors";
import type { NotesFiles } from "./notes-files";
import { applyImportPlan, loadSourceMap } from "./notes-import-apply";
import { fileName, isStorable, referencedFiles } from "./notes-import-obsidian-files";
import { attachmentKind } from "./notes-import-obsidian-parse";
import { planObsidianImport, type VaultFile, vaultFiles } from "./notes-import-obsidian-plan";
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
    const files = unzipVault(new Uint8Array(await zip.arrayBuffer()));
    const stored = dryRun ? new Map<string, Attachment>() : await this.storeAttachments(userId, files);
    const plan = planObsidianImport(files, loadSourceMap(userId, "obsidian"), dryRun, Date.now(), stored);
    return applyImportPlan(this.sync, userId, "obsidian", plan);
  }

  private async storeAttachments(userId: number, files: VaultFile[]): Promise<Map<string, Attachment>> {
    const { notes, others } = vaultFiles(files);
    const decoder = new TextDecoder();
    const bodies = notes.map((note) => ({ path: note.path, body: decoder.decode(note.bytes) }));
    const stored = new Map<string, Attachment>();
    for (const file of referencedFiles(bodies, others).filter((f) => isStorable(f.path))) {
      const saved = await this.files.store(userId, file.bytes, fileName(file.path));
      stored.set(file.path, {
        kind: attachmentKind(file.path),
        url: saved.url,
        name: saved.name ?? fileName(file.path),
        hash: saved.hash,
        size: saved.size,
        ...(saved.mime ? { mime: saved.mime } : {}),
      });
    }
    return stored;
  }
}
