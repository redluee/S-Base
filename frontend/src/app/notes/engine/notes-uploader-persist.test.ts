import { describe, expect, test } from "bun:test";
import type { Attachment } from "@backend/shared/notes";
import type { NotesFileResult } from "@backend/types/notes";
import { createNotesUploader } from "./notes-uploader";
import { memoryUploadStorage } from "./pending-uploads-db";
import { entry, photo, result } from "./uploader-test-fixtures";

describe("notes uploader persistence", () => {
  const base = (update: (attachments: Attachment[]) => Promise<void>, upload: () => Promise<NotesFileResult>) => {
    const storage = memoryUploadStorage();
    const uploader = createNotesUploader({
      storage,
      upload,
      getItem: (id) => (id === "e1" ? entry("e1") : undefined),
      update: (_e, attachments) => update(attachments),
      isOnline: () => true,
      isReady: () => true,
      now: () => 1000,
    });
    return { storage, uploader };
  };

  test("removes the blob only after the entry update is persisted", async () => {
    let release: () => void = () => undefined;
    let blobDuringUpdate = 0;
    const { storage, uploader } = base(
      () =>
        new Promise<void>((resolve) => {
          blobDuringUpdate = storage.current().length;
          release = resolve;
        }),
      async () => result("a.jpg"),
    );
    await uploader.queue("e1", [photo("a.jpg")]);
    const done = uploader.flush();
    await new Promise((r) => setTimeout(r, 0));
    expect(blobDuringUpdate).toBe(1);
    expect(storage.current()).toHaveLength(1);
    release();
    await done;
    expect(storage.current()).toEqual([]);
  });

  test("retries only the update step when the update fails", async () => {
    let uploads = 0;
    let fail = true;
    const { storage, uploader } = base(
      async () => {
        if (fail) throw new Error("notes.schemaOutdated");
      },
      async () => {
        uploads += 1;
        return result("a.jpg");
      },
    );
    await uploader.queue("e1", [photo("a.jpg")]);
    await uploader.flush();
    expect(uploads).toBe(1);
    expect(storage.current()[0]?.attachment?.url).toBe("/uploads/notes/a.jpg");
    fail = false;
    const record = storage.current()[0];
    if (record) await storage.put({ ...record, nextAttempt: 0 });
    await uploader.flush();
    expect(uploads).toBe(1);
    expect(storage.current()).toEqual([]);
  });

  test("runs once more when a flush is requested while one runs", async () => {
    let runs = 0;
    const storage = memoryUploadStorage();
    const uploader = createNotesUploader({
      storage,
      upload: async (file) => result(file.name),
      getItem: () => entry("e1"),
      update: () => undefined,
      isOnline: () => true,
      isReady: () => true,
      lock: async (task) => {
        runs += 1;
        await task();
      },
    });
    const first = uploader.flush();
    await uploader.queue("e1", [photo("late.jpg")]);
    void uploader.flush();
    await first;
    expect(runs).toBe(2);
    expect(storage.current()).toEqual([]);
  });

  test("does not upload again what another tab already finished", async () => {
    let uploads = 0;
    const storage = memoryUploadStorage();
    const make = () =>
      createNotesUploader({
        storage,
        upload: async (file) => {
          uploads += 1;
          return result(file.name);
        },
        getItem: () => entry("e1"),
        update: () => undefined,
        isOnline: () => true,
        isReady: () => true,
      });
    const a = make();
    await a.queue("e1", [photo("a.jpg")]);
    const b = make();
    await b.load();
    await a.flush();
    await b.flush();
    expect(uploads).toBe(1);
  });
});
