import { mkdir, rm } from "fs/promises";
import { dirname, join } from "path";
import { zipSync } from "fflate";
import { and, eq, isNull } from "drizzle-orm";
import db from "../../db/client";
import { notesItems } from "../../db/schema/notes";
import type { NotesItem } from "../../shared/notes";
import type { NotesExportKind } from "../../types/notes";
import { exportPaths, mediaUrls, toMarkdown } from "./notes-export-format";
import { toNotesItem } from "./notes-records";

const encoder = new TextEncoder();

export class NotesExport {
  items(userId: number, kind: NotesExportKind): NotesItem[] {
    return db
      .select()
      .from(notesItems)
      .where(and(eq(notesItems.userId, userId), isNull(notesItems.deletedAt)))
      .all()
      .map(toNotesItem)
      .filter((item) => kind === "full" || !item.private);
  }

  files(userId: number, kind: NotesExportKind): Map<string, string> {
    const items = this.items(userId, kind);
    const files = new Map<string, string>();
    for (const [path, item] of exportPaths(items)) files.set(path, toMarkdown(item));
    if (kind === "full") files.set("media.txt", `${mediaUrls(items).join("\n")}\n`);
    return files;
  }

  async zip(userId: number, kind: NotesExportKind): Promise<Uint8Array> {
    const entries: Record<string, Uint8Array> = {};
    for (const [path, content] of this.files(userId, kind)) entries[path] = encoder.encode(content);
    return zipSync(entries);
  }

  async writeNightly(backupDir: string): Promise<void> {
    const userIds = new Set(
      db
        .selectDistinct({ userId: notesItems.userId })
        .from(notesItems)
        .all()
        .map((row) => row.userId),
    );
    const root = join(backupDir, "notes-export");
    for (const userId of userIds) {
      await rm(join(root, String(userId)), { recursive: true, force: true });
      for (const kind of ["full", "safe"] as const) {
        const base = join(root, String(userId), kind);
        await mkdir(base, { recursive: true });
        for (const [path, content] of this.files(userId, kind)) {
          const target = join(base, path);
          await mkdir(dirname(target), { recursive: true });
          await Bun.write(target, content);
        }
      }
    }
  }
}
