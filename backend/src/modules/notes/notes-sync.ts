import type { NotesChange, NotesItem } from "../../shared/notes";
import type { NotesSyncRequest, NotesSyncResponse, NotesVersion } from "../../types/notes";
import { notImplemented } from "./notes-pending";
import type { NotesSearch } from "./notes-search";

export class NotesSync {
  constructor(private readonly search: NotesSearch) {}

  sync(_userId: number, _request: NotesSyncRequest): NotesSyncResponse {
    void this.search;
    return notImplemented();
  }

  applyServerChange(_userId: number, _change: NotesChange, _deviceId: string): NotesItem {
    return notImplemented();
  }

  get(_userId: number, _id: string): NotesItem {
    return notImplemented();
  }

  versions(_userId: number, _id: string): NotesVersion[] {
    return notImplemented();
  }

  resolve(_userId: number, _id: string, _revision: number, _deviceId: string): NotesItem {
    return notImplemented();
  }

  purge(_userId: number, _id: string): void {
    notImplemented();
  }
}
