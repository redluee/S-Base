import type { NotesFileResult } from "../../types/notes";
import { notImplemented } from "./notes-pending";

export class NotesFiles {
  async upload(_userId: number, _body: unknown): Promise<NotesFileResult> {
    return notImplemented();
  }

  find(_userId: number, _hash: string): NotesFileResult {
    return notImplemented();
  }

  ownsFile(_userId: number, _filename: string): boolean {
    return false;
  }
}
