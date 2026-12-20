import db from "../../db/client";
import { NOTES_SCHEMA_VERSION, type NotesChange, type NotesItem } from "../../shared/notes";
import type { NotesChangeResult, NotesSyncRequest, NotesSyncResponse, NotesVersion } from "../../types/notes";
import { ConflictError, NotFoundError, ValidationError } from "../../utils/errors";
import type { NotesSearch } from "./notes-search";
import {
  addVersion,
  changedIdsBetween,
  changeToItem,
  deleteItem,
  findRow,
  itemsSince,
  latestSeq,
  type NotesDb,
  nextSeq,
  ownedRow,
  rowToItem,
  saveItem,
  versionRow,
  versionRows,
} from "./notes-sync-store";
import { validateChange } from "./notes-validate";

const PAGE_SIZE = 1000;

export class NotesSync {
  constructor(private readonly search: NotesSearch) {}

  sync(userId: number, request: NotesSyncRequest): NotesSyncResponse {
    if (request.schemaVersion < NOTES_SCHEMA_VERSION && request.changes.length > 0) {
      throw new ConflictError("notes.schemaOutdated", { schemaVersion: NOTES_SCHEMA_VERSION });
    }
    const changes = request.changes.map(validateChange);
    const results = db.transaction((tx) =>
      changes.map((change) => this.apply(tx, userId, change, request.deviceId, false).result),
    );
    const rows = itemsSince(userId, request.since, PAGE_SIZE + 1);
    const more = rows.length > PAGE_SIZE;
    const page = more ? rows.slice(0, PAGE_SIZE) : rows;
    const seq = more ? (page.at(-1)?.seq ?? request.since) : Math.max(request.since, latestSeq(userId));
    const purged = changedIdsBetween(userId, request.since, seq).filter((id) => !findRow(db, id));
    return {
      seq,
      schemaVersion: NOTES_SCHEMA_VERSION,
      items: page.map(rowToItem),
      results,
      more,
      purged,
    };
  }

  applyServerChange(userId: number, change: NotesChange, deviceId: string): NotesItem {
    const valid = validateChange(change);
    return db.transaction((tx) => this.apply(tx, userId, valid, deviceId, true).item);
  }

  get(userId: number, id: string): NotesItem {
    return rowToItem(ownedRow(db, userId, id));
  }

  versions(userId: number, id: string): NotesVersion[] {
    ownedRow(db, userId, id);
    return versionRows(id).map((row) => ({
      revision: row.revision,
      baseRevision: row.baseRevision,
      deviceId: row.deviceId,
      conflict: row.conflict,
      createdAt: row.createdAt,
      item: JSON.parse(row.snapshot),
    }));
  }

  resolve(userId: number, id: string, revision: number, deviceId: string): NotesItem {
    const item = db.transaction((tx) => {
      const row = ownedRow(tx, userId, id);
      const version = versionRow(tx, id, revision);
      if (!version) throw new NotFoundError("notes.versionNotFound");
      const snapshot: NotesItem = JSON.parse(version.snapshot);
      const now = Date.now();
      const resolved = {
        ...snapshot,
        revision: row.revision + 1,
        seq: nextSeq(tx, userId, id, now),
        updatedAt: now,
        conflict: false,
      };
      saveItem(tx, userId, resolved, true);
      addVersion(tx, userId, resolved, row.revision, deviceId, false);
      return resolved;
    });
    this.search.index(userId, item);
    return item;
  }

  purge(userId: number, id: string): void {
    db.transaction((tx) => {
      ownedRow(tx, userId, id);
      deleteItem(tx, id);
      nextSeq(tx, userId, id, Date.now());
    });
    this.search.remove(id);
  }

  private apply(
    tx: NotesDb,
    userId: number,
    change: NotesChange,
    deviceId: string,
    force: boolean,
  ): { item: NotesItem; result: NotesChangeResult } {
    const existing = findRow(tx, change.id);
    if (existing && existing.userId !== userId) throw new NotFoundError("notes.itemNotFound");
    if (existing && existing.type !== change.type) throw new ValidationError("notes.invalidItem", { id: change.id });
    const now = Date.now();
    const seq = nextSeq(tx, userId, change.id, now);
    if (!existing) {
      const item = changeToItem(change, { revision: 1, seq, updatedAt: now, conflict: false });
      saveItem(tx, userId, item, false);
      addVersion(tx, userId, item, change.baseRevision, deviceId, false);
      this.search.index(userId, item);
      return { item, result: { id: item.id, status: "accepted", revision: 1 } };
    }
    const revision = existing.revision + 1;
    if (force || change.baseRevision === existing.revision) {
      const item = changeToItem(
        { ...change, createdAt: existing.createdAt },
        { revision, seq, updatedAt: now, conflict: existing.conflict },
      );
      saveItem(tx, userId, item, true);
      addVersion(tx, userId, item, change.baseRevision, deviceId, false);
      this.search.index(userId, item);
      return { item, result: { id: item.id, status: "accepted", revision } };
    }
    const incoming = changeToItem(change, { revision, seq, updatedAt: now, conflict: true });
    addVersion(tx, userId, incoming, change.baseRevision, deviceId, true);
    const kept = { ...rowToItem(existing), revision, seq, updatedAt: now, conflict: true };
    saveItem(tx, userId, kept, true);
    this.search.index(userId, kept);
    return { item: kept, result: { id: kept.id, status: "conflict", revision } };
  }
}
