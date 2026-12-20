import type { NotesItem } from "../../shared/notes";
import type { NotesSearchHit } from "../../types/notes";
import { notImplemented } from "./notes-pending";

export class NotesSearch {
  index(_userId: number, _item: NotesItem): void {}

  remove(_itemId: string): void {}

  search(_userId: number, _query: string, _limit: number): NotesSearchHit[] {
    return notImplemented();
  }
}
