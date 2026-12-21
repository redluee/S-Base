import { unzipSync } from "fflate";
import type { Attachment } from "../../shared/notes";
import type { NotesImportResult } from "../../types/notes-import";
import { ValidationError } from "../../utils/errors";
import type { NotesFiles } from "./notes-files";
import { applyImportPlan, loadSourceMap, settleImportPlan } from "./notes-import-apply";
import { fileName, isStorable, referencedFiles } from "./notes-import-obsidian-files";
import { attachmentKind } from "./notes-import-obsidian-parse";
import { planObsidianImport, type VaultFile, vaultFiles } from "./notes-import-obsidian-plan";
import type { NotesSync } from "./notes-sync";

const NOTE_SOURCE = "obsidian:note:";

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
    const sources = loadSourceMap(userId, "obsidian");
    const now = Date.now();
    const stored = dryRun ? new Map<string, Attachment>() : await this.storeAttachments(userId, files, sources, now);
    const plan = planObsidianImport(files, sources, dryRun, now, stored);
    return applyImportPlan(this.sync, userId, "obsidian", plan);
  }

  private appliedNotePaths(userId: number, files: VaultFile[], sources: Map<string, string>, now: number): Set<string> {
    const draft = planObsidianImport(files, sources, false, now);
    const applied = new Set(settleImportPlan(userId, "obsidian", draft).apply.map((change) => change.id));
    return new Set(
      draft.sources
        .filter((link) => applied.has(link.itemId) && link.sourceId.startsWith(NOTE_SOURCE))
        .map((link) => link.sourceId.slice(NOTE_SOURCE.length)),
    );
  }

  private async storeAttachments(
    userId: number,
    files: VaultFile[],
    sources: Map<string, string>,
    now: number,
  ): Promise<Map<string, Attachment>> {
    const { notes, others } = vaultFiles(files);
    const applied = this.appliedNotePaths(userId, files, sources, now);
    const decoder = new TextDecoder();
    const bodies = notes
      .filter((note) => applied.has(note.path))
      .map((note) => ({ path: note.path, body: decoder.decode(note.bytes) }));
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
