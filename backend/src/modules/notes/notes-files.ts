import { and, eq } from "drizzle-orm";
import db from "../../db/client";
import { notesFiles } from "../../db/schema/notes";
import type { NotesFileResult } from "../../types/notes";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { UPLOAD_URL_PREFIX, removeUpload, saveUpload } from "../../utils/uploads";

export const NOTES_FILE_EXTENSIONS = [
  "jpg",
  "jpeg",
  "png",
  "webp",
  "gif",
  "heic",
  "heif",
  "avif",
  "bmp",
  "mp4",
  "mov",
  "webm",
  "mp3",
  "m4a",
  "m4v",
  "3gp",
  "mkv",
  "aac",
  "ogg",
  "oga",
  "opus",
  "wav",
  "flac",
  "json",
  "pdf",
  "doc",
  "docx",
  "xls",
  "xlsx",
  "ppt",
  "pptx",
  "odt",
  "ods",
  "odp",
  "rtf",
  "txt",
  "csv",
  "md",
  "zip",
];
export const NOTES_FILE_MAX_BYTES = 200 * 1024 * 1024;

type FileRow = typeof notesFiles.$inferSelect;

function toResult(row: FileRow, existing: boolean): NotesFileResult {
  return { url: row.url, hash: row.hash, size: row.size, name: row.name, mime: row.mime, existing };
}

export class NotesFiles {
  async upload(userId: number, body: unknown): Promise<NotesFileResult> {
    const file = (body as { file?: File } | null | undefined)?.file;
    if (!file || typeof file.arrayBuffer !== "function") throw new ValidationError("upload.noFile");
    if (file.size > NOTES_FILE_MAX_BYTES) throw new ValidationError("upload.tooLarge");
    const hash = new Bun.CryptoHasher("sha256").update(await file.arrayBuffer()).digest("hex");
    const known = this.row(userId, hash);
    if (known) return toResult(known, true);
    const saved = await saveUpload(body, "notes", NOTES_FILE_EXTENSIONS, NOTES_FILE_MAX_BYTES);
    const values = {
      userId,
      hash,
      url: saved.filePath,
      name: saved.originalName,
      mime: file.type || null,
      size: file.size,
      createdAt: Date.now(),
    };
    const inserted = db.insert(notesFiles).values(values).onConflictDoNothing().returning().get();
    if (inserted) return toResult(inserted, false);
    await removeUpload(saved.filename);
    const winner = this.row(userId, hash);
    if (!winner) throw new NotFoundError("notes.fileNotFound");
    return toResult(winner, true);
  }

  store(userId: number, bytes: Uint8Array, name: string): Promise<NotesFileResult> {
    return this.upload(userId, { file: new File([bytes], name, { type: Bun.file(name).type }) });
  }

  find(userId: number, hash: string): NotesFileResult {
    const row = this.row(userId, hash);
    if (!row) throw new NotFoundError("notes.fileNotFound");
    return toResult(row, true);
  }

  ownsFile(userId: number, filename: string): boolean {
    return (
      db
        .select({ id: notesFiles.id })
        .from(notesFiles)
        .where(and(eq(notesFiles.userId, userId), eq(notesFiles.url, `${UPLOAD_URL_PREFIX}${filename}`)))
        .get() !== undefined
    );
  }

  private row(userId: number, hash: string): FileRow | undefined {
    return db
      .select()
      .from(notesFiles)
      .where(and(eq(notesFiles.userId, userId), eq(notesFiles.hash, hash)))
      .get();
  }
}
