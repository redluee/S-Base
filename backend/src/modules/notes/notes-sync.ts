import db from "../../db/client";
import { NOTES_SCHEMA_VERSION, type NotesChange, type NotesItem } from "../../shared/notes";
import type { NotesChangeResult, NotesSyncRequest, NotesSyncResponse, NotesVersion } from "../../types/notes";
import { AppError, ConflictError, NotFoundError, ValidationError } from "../../utils/errors";
import { removeUpload, uploadFilenameOf } from "../../utils/uploads";
import type { NotesSearch } from "./notes-search";
import {
  addVersion,
  changedIdsBetween,
  changeToItem,
  deleteFileRows,
  deleteItem,
  findRow,
  itemMedia,
  itemsSince,
  latestSeq,
  type NotesDb,
  nextSeq,
  ownedRow,
  rowToItem,
  saveItem,
  userMedia,
  versionRow,
  versionRows,
} from "./notes-sync-store";
import { NotesTrash, trashStamp } from "./notes-trash";
import { validateChange } from "./notes-validate";

const PAGE_SIZE = 1000;

export class NotesSync {
  private readonly trash = new NotesTrash();

  constructor(private readonly search: NotesSearch) {}

  async sync(userId: number, request: NotesSyncRequest): Promise<NotesSyncResponse> {
    if (request.schemaVersion < NOTES_SCHEMA_VERSION && request.changes.length > 0) {
      throw new ConflictError("notes.schemaOutdated", { schemaVersion: NOTES_SCHEMA_VERSION });
    }
    const results = db.transaction((tx) =>
      request.changes.map((change) => this.applyOrReject(tx, userId, change, request.deviceId)),
    );
    await this.purgeDue(userId);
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

  private async purgeDue(userId: number): Promise<void> {
    for (const id of this.trash.dueIds(userId)) {
      try {
        await this.purge(userId, id);
      } catch (error) {
        if (!(error instanceof NotFoundError)) throw error;
      }
    }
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

  async purge(userId: number, id: string): Promise<void> {
    const removed = db.transaction((tx) => {
      ownedRow(tx, userId, id);
      const media = itemMedia(tx, id);
      deleteItem(tx, id);
      nextSeq(tx, userId, id, Date.now());
      const kept = userMedia(tx, userId);
      return deleteFileRows(
        tx,
        userId,
        media.filter((url) => !kept.has(url)),
      );
    });
    this.search.remove(id);
    for (const url of removed) {
      const filename = uploadFilenameOf(url);
      if (filename) await removeUpload(filename);
    }
  }

  private applyOrReject(tx: NotesDb, userId: number, change: NotesChange, deviceId: string): NotesChangeResult {
    try {
      if (change.baseRevision > 0 && !findRow(tx, change.id)) {
        nextSeq(tx, userId, change.id, Date.now());
        return { id: change.id, status: "purged", revision: 0 };
      }
      return this.apply(tx, userId, validateChange(change), deviceId, false).result;
    } catch (error) {
      if (!(error instanceof AppError) || error.status >= 500) throw error;
      const row = findRow(tx, change.id);
      const revision = row && row.userId === userId ? row.revision : 0;
      return { id: change.id, status: "rejected", revision, error: error.key };
    }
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
    const stamped = { ...change, deletedAt: trashStamp(existing?.deletedAt ?? null, change.deletedAt, now) };
    if (!existing) {
      const item = changeToItem(stamped, { revision: 1, seq, updatedAt: now, conflict: false });
      saveItem(tx, userId, item, false);
      addVersion(tx, userId, item, change.baseRevision, deviceId, false);
      this.search.index(userId, item);
      return { item, result: { id: item.id, status: "accepted", revision: 1 } };
    }
    const revision = existing.revision + 1;
    if (force || change.baseRevision === existing.revision) {
      const item = changeToItem(
        { ...stamped, createdAt: existing.createdAt },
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
