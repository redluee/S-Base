import type { NotesExportKind } from "../../types/notes";
import { notImplemented } from "./notes-pending";

export class NotesExport {
  async zip(_userId: number, _kind: NotesExportKind): Promise<Uint8Array> {
    return notImplemented();
  }

  async writeNightly(_backupDir: string): Promise<void> {
    notImplemented();
  }
}
